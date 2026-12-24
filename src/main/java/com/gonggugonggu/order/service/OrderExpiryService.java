package com.gonggugonggu.order.service;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.payment.OrderPaymentSettlement;
import com.gonggugonggu.payment.TossGateway;
import com.gonggugonggu.payment.TossPayment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class OrderExpiryService {
    private final OrderRepository orders;
    private final GroupBuyRepository groupBuys;
    private final MemberRepository members;
    private final TossGateway toss;
    private final OrderPaymentSettlement settlement;

    public OrderExpiryService(OrderRepository orders, GroupBuyRepository groupBuys, MemberRepository members,
                              TossGateway toss, OrderPaymentSettlement settlement) {
        this.orders = orders;
        this.groupBuys = groupBuys;
        this.members = members;
        this.toss = toss;
        this.settlement = settlement;
    }

    @Transactional
    public void expire(Long orderId, Instant now) {
        Order candidate = orders.findById(orderId).orElse(null);
        if (candidate == null) return;
        GroupBuy groupBuy = groupBuys.findWithLockById(candidate.getGroupBuy().getId())
                .orElseThrow();
        Order order = orders.findWithLockById(orderId).orElseThrow();
        if (order.getStatus() != OrderStatus.PAYMENT_PENDING || order.getPaymentExpiresAt().isAfter(now)) return;
        TossPayment remote = order.getTossAmount() > 0 && toss.configured()
                ? toss.findByOrderId(order.getTossOrderId()).orElse(null) : null;
        Member member = members.findWithLockByEmail(order.getMember().getEmail()).orElseThrow();
        if (remote != null && "DONE".equals(remote.status())) {
            settlement.settle(groupBuy, order, member, remote);
            return;
        }
        groupBuy.releaseReservation(order.getQuantity());
        member.releaseReservedPoints(order.getPointAmount());
        order.markExpired();
    }
}
