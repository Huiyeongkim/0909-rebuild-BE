package com.gonggugonggu.payment;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.notification.service.NotificationService;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.point.domain.PointTransaction;
import com.gonggugonggu.point.repository.PointTransactionRepository;
import org.springframework.stereotype.Component;

@Component
public class OrderPaymentSettlement {
    private final PointTransactionRepository points;
    private final NotificationService notifications;

    public OrderPaymentSettlement(PointTransactionRepository points, NotificationService notifications) {
        this.points = points;
        this.notifications = notifications;
    }

    public void settle(GroupBuy groupBuy, Order order, Member member, TossPayment payment) {
        if (!"DONE".equals(payment.status()) || payment.paymentKey() == null
                || !order.getTossOrderId().equals(payment.orderId())
                || order.getTossAmount() != payment.totalAmount()) {
            throw new TossPaymentException("Toss 결제 정보가 주문과 일치하지 않습니다.");
        }
        order.markPaidWithToss(payment.paymentKey());
        member.confirmReservedPoints(order.getPointAmount());
        if (order.getPointAmount() > 0) {
            points.save(PointTransaction.orderSpend(member, order.getId(), order.getPointAmount()));
        }
        int previousPaidQuantity = groupBuy.getPaidQuantity();
        groupBuy.confirmReservation(order.getQuantity());
        notifications.paymentConfirmed(groupBuy, order, previousPaidQuantity);
    }
}
