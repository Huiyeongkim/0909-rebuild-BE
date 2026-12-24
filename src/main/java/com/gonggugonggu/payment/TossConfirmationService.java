package com.gonggugonggu.payment;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.dto.OrderResponse;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.order.service.OrderNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

@Service
public class TossConfirmationService {
    private final OrderRepository orders;
    private final GroupBuyRepository groupBuys;
    private final MemberRepository members;
    private final TossGateway toss;
    private final OrderPaymentSettlement settlement;

    public TossConfirmationService(OrderRepository orders, GroupBuyRepository groupBuys,
                                   MemberRepository members, TossGateway toss,
                                   OrderPaymentSettlement settlement) {
        this.orders = orders;
        this.groupBuys = groupBuys;
        this.members = members;
        this.toss = toss;
        this.settlement = settlement;
    }

    @Transactional
    public OrderResponse confirm(String email, Long orderId, TossConfirmationRequest request) {
        if (request.paymentKey().length() > 200 || request.amount() <= 0) {
            throw new IllegalArgumentException("Toss 결제 정보가 올바르지 않습니다.");
        }
        Long groupBuyId = orders.findGroupBuyIdByIdAndMemberEmail(orderId, email)
                .orElseThrow(OrderNotFoundException::new);
        GroupBuy groupBuy = groupBuys.findWithLockById(groupBuyId).orElseThrow();
        Order order = orders.findWithLockById(orderId).orElseThrow(OrderNotFoundException::new);
        if (!order.getTossOrderId().equals(request.tossOrderId())
                || order.getTossAmount() != request.amount()) {
            throw new IllegalArgumentException("결제 금액이나 주문번호가 일치하지 않습니다.");
        }
        if (order.getStatus() == OrderStatus.PAID) {
            if (!request.paymentKey().equals(order.getPaymentKey())) {
                throw new IllegalStateException("다른 결제 키로 이미 승인된 주문입니다.");
            }
            return OrderResponse.from(order);
        }
        if (order.getStatus() != OrderStatus.PAYMENT_PENDING) {
            throw new IllegalStateException("결제 대기 주문이 아닙니다.");
        }
        TossPayment payment = toss.findByOrderId(order.getTossOrderId()).orElse(null);
        if (payment == null || !"DONE".equals(payment.status())) {
            if (!Instant.now().isBefore(order.getPaymentExpiresAt())) {
                throw new IllegalStateException("결제 시도가 만료되었습니다.");
            }
            payment = toss.confirm(request.paymentKey(), order.getTossOrderId(),
                    order.getTossAmount(), idempotencyKey(order, request.paymentKey()));
        }
        if (!request.paymentKey().equals(payment.paymentKey())) {
            throw new TossPaymentException("Toss 결제 키가 일치하지 않습니다.");
        }
        Member member = members.findWithLockByEmail(email).orElseThrow();
        settlement.settle(groupBuy, order, member, payment);
        orders.flush();
        return OrderResponse.from(order);
    }

    private String idempotencyKey(Order order, String paymentKey) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(order.getTossOrderId().concat(":" + paymentKey)
                            .getBytes(StandardCharsets.UTF_8));
            return "confirm-" + order.getId() + "-" + HexFormat.of().formatHex(hash, 0, 12);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", exception);
        }
    }
}
