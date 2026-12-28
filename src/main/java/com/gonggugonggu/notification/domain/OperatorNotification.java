package com.gonggugonggu.notification.domain;

import com.gonggugonggu.common.entity.BaseEntity;
import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.product.domain.Product;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "operator_notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OperatorNotification extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private Member recipient;

    @Column(name = "event_key", nullable = false, length = 80, unique = true)
    private String eventKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private NotificationType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_buy_id")
    private GroupBuy groupBuy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "order_id")
    private Long orderId;

    private Integer quantity;

    @Column(name = "paid_quantity")
    private Integer paidQuantity;

    @Column(name = "target_quantity")
    private Integer targetQuantity;

    @Column(name = "read_at")
    private Instant readAt;

    private OperatorNotification(Member recipient, String eventKey, NotificationType type,
                                 GroupBuy groupBuy, Product product, Long orderId, Integer quantity,
                                 Integer paidQuantity, Integer targetQuantity) {
        this.recipient = recipient;
        this.eventKey = eventKey;
        this.type = type;
        this.groupBuy = groupBuy;
        this.product = product;
        this.orderId = orderId;
        this.quantity = quantity;
        this.paidQuantity = paidQuantity;
        this.targetQuantity = targetQuantity;
    }

    public static OperatorNotification orderPaid(Order order) {
        return new OperatorNotification(order.getProduct().getOwner(),
                "ORDER_PAID-" + order.getId(), NotificationType.ORDER_PAID, order.getGroupBuy(),
                order.getProduct(), order.getId(), order.getQuantity(), null, null);
    }

    public static OperatorNotification targetReached(GroupBuy groupBuy) {
        return new OperatorNotification(groupBuy.getProduct().getOwner(),
                "TARGET_REACHED-" + groupBuy.getId(), NotificationType.TARGET_REACHED, groupBuy,
                groupBuy.getProduct(), null, null, groupBuy.getPaidQuantity(), groupBuy.getTargetQuantity());
    }

    public void markRead(Instant now) {
        if (readAt == null) readAt = now;
    }
}
