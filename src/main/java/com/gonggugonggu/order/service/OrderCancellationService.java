package com.gonggugonggu.order.service;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.CancellationReason;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.domain.OrderReturnStatus;
import com.gonggugonggu.order.dto.OrderResponse;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.payment.OrderPaymentSettlement;
import com.gonggugonggu.payment.TossGateway;
import com.gonggugonggu.payment.TossPayment;
import com.gonggugonggu.payment.TossPaymentException;
import com.gonggugonggu.payment.TossUnavailableException;
import com.gonggugonggu.point.domain.PointTransaction;
import com.gonggugonggu.point.repository.PointTransactionRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class OrderCancellationService {
    private final OrderRepository orders;
    private final GroupBuyRepository groupBuys;
    private final MemberRepository members;
    private final PointTransactionRepository points;
    private final TossGateway toss;
    private final OrderPaymentSettlement settlement;
    private final EntityManager entityManager;

    public OrderCancellationService(OrderRepository orders, GroupBuyRepository groupBuys,
                                    MemberRepository members, PointTransactionRepository points,
                                    TossGateway toss, OrderPaymentSettlement settlement,
                                    EntityManager entityManager) {
        this.orders = orders;
        this.groupBuys = groupBuys;
        this.members = members;
        this.points = points;
        this.toss = toss;
        this.settlement = settlement;
        this.entityManager = entityManager;
    }

    @Transactional
    public OrderResponse request(String email, Long orderId) {
        Long groupBuyId = orders.findGroupBuyIdByIdAndMemberEmail(orderId, email)
                .orElseThrow(OrderNotFoundException::new);
        GroupBuy groupBuy = groupBuys.findWithLockById(groupBuyId).orElseThrow();
        Order order = orders.findWithLockById(orderId).orElseThrow(OrderNotFoundException::new);
        if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.CANCEL_REQUESTED) {
            return OrderResponse.from(order);
        }
        if (!order.canCancel(Instant.now())) {
            throw new IllegalStateException("취소 가능한 주문 상태가 아닙니다.");
        }
        if (order.getStatus() == OrderStatus.PAYMENT_PENDING) {
            TossPayment remote = order.getTossAmount() > 0 && toss.configured()
                    ? toss.findByOrderId(order.getTossOrderId()).orElse(null) : null;
            if (remote != null && (!order.getTossOrderId().equals(remote.orderId())
                    || order.getTossAmount() != remote.totalAmount())) {
                throw new TossPaymentException("Toss 결제 정보가 주문과 일치하지 않습니다.");
            }
            Member member = members.findWithLockByEmail(email).orElseThrow();
            if (remote != null && "DONE".equals(remote.status())) {
                settlement.settle(groupBuy, order, member, remote);
            } else {
                if (remote != null && !switch (remote.status()) {
                    case "READY", "IN_PROGRESS", "CANCELED", "ABORTED", "EXPIRED" -> true;
                    default -> false;
                }) {
                    throw new TossPaymentException("Toss 결제 상태를 확인할 수 없습니다.");
                }
                groupBuy.releaseReservation(order.getQuantity());
                member.releaseReservedPoints(order.getPointAmount());
                order.cancelPending(Instant.now());
                orders.flush();
                return OrderResponse.from(order);
            }
        }
        if (order.getStatus() != OrderStatus.PAID) {
            throw new IllegalStateException("취소 가능한 주문이 아닙니다.");
        }
        decreasePaidQuantity(groupBuy, order.getQuantity());
        order.requestCancellation(Instant.now(), CancellationReason.CUSTOMER_REQUEST);
        if (groupBuy.getStatus() == GroupBuyStatus.SUCCEEDED) order.cancelRequestedShipment();
        if (order.getTossAmount() == 0) {
            Member member = members.findWithLockByEmail(email).orElseThrow();
            complete(order, member);
        }
        orders.flush();
        return OrderResponse.from(order);
    }

    @Transactional
    public void retry(Long orderId) {
        Order candidate = orders.findById(orderId).orElse(null);
        if (candidate == null) return;
        groupBuys.findWithLockById(candidate.getGroupBuy().getId()).orElseThrow();
        Order order = orders.findWithLockById(orderId).orElseThrow();
        if (order.getStatus() != OrderStatus.CANCEL_REQUESTED) return;
        if (order.getTossAmount() <= 0 || order.getPaymentKey() == null) {
            throw new IllegalStateException("Toss 취소 대기 주문 정보가 올바르지 않습니다.");
        }
        TossPayment remote = toss.findByOrderId(order.getTossOrderId())
                .orElseThrow(TossUnavailableException::new);
        validateRemote(order, remote);
        if ("DONE".equals(remote.status())) {
            remote = toss.cancel(order.getPaymentKey(),
                    order.getReturnStatus() == OrderReturnStatus.REFUND_PENDING
                            ? "공동구매 반품 환불" : "공동구매 주문 취소",
                    "cancel-" + order.getId());
            validateRemote(order, remote);
        }
        if (!"CANCELED".equals(remote.status())) {
            throw new TossPaymentException("Toss 전액 취소를 확인할 수 없습니다.");
        }
        Member member = members.findWithLockByEmail(order.getMember().getEmail()).orElseThrow();
        complete(order, member);
        orders.flush();
    }

    @Transactional
    public void cancelFailed(Long orderId) {
        Order candidate = orders.findById(orderId).orElse(null);
        if (candidate == null) return;
        GroupBuy groupBuy = groupBuys.findWithLockById(candidate.getGroupBuy().getId()).orElseThrow();
        Order order = orders.findWithLockById(orderId).orElseThrow();
        if (groupBuy.getStatus() != GroupBuyStatus.FAILED || order.getStatus() != OrderStatus.PAID) return;
        decreasePaidQuantity(groupBuy, order.getQuantity());
        order.requestCancellation(Instant.now(), CancellationReason.GROUP_BUY_FAILED);
        if (order.getTossAmount() == 0) {
            Member member = members.findWithLockByEmail(order.getMember().getEmail()).orElseThrow();
            complete(order, member);
        }
        orders.flush();
    }

    private void validateRemote(Order order, TossPayment remote) {
        if (!order.getPaymentKey().equals(remote.paymentKey())
                || !order.getTossOrderId().equals(remote.orderId())
                || order.getTossAmount() != remote.totalAmount()) {
            throw new TossPaymentException("Toss 취소 정보가 주문과 일치하지 않습니다.");
        }
    }

    void decreasePaidQuantity(GroupBuy groupBuy, int quantity) {
        if (groupBuys.decreasePaidQuantityIfEnough(groupBuy.getId(), quantity, Instant.now()) != 1) {
            throw new IllegalStateException("결제 완료 수량이 올바르지 않습니다.");
        }
        entityManager.refresh(groupBuy);
    }

    void complete(Order order, Member member) {
        boolean returning = order.getReturnStatus() == OrderReturnStatus.REFUND_PENDING;
        order.completeCancellation(Instant.now());
        if (order.getPointAmount() > 0) {
            member.refundPoints(order.getPointAmount());
            points.save(PointTransaction.orderRefund(member, order.getId(), order.getPointAmount()));
        }
        if (returning) {
            points.findByEventKey("purchase-reward:" + order.getId()).ifPresent(reward -> {
                member.revokePurchasePoints(reward.getAmount());
                points.save(PointTransaction.purchaseRewardReversal(member, order.getId(), reward.getAmount()));
            });
        }
    }
}
