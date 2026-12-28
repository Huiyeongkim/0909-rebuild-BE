package com.gonggugonggu.order.domain;

import com.gonggugonggu.address.domain.MemberAddress;
import com.gonggugonggu.common.entity.BaseEntity;
import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.member.domain.Member;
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
import java.util.Objects;
import java.util.UUID;

@Entity(name = "PurchaseOrder")
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_buy_id")
    private GroupBuy groupBuy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", nullable = false, length = 20)
    private OrderType orderType;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "toss_order_id", nullable = false, length = 64)
    private String tossOrderId;

    @Column(name = "address_id", nullable = false)
    private Long addressId;

    @Column(name = "product_name", nullable = false, length = 120)
    private String productName;

    @Column(name = "thumbnail_image_id")
    private Long thumbnailImageId;

    @Column(name = "unit_price", nullable = false)
    private long unitPrice;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "total_price", nullable = false)
    private long totalPrice;

    @Column(name = "point_amount", nullable = false)
    private long pointAmount;

    @Column(name = "toss_amount", nullable = false)
    private long tossAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 24)
    private PaymentStatus paymentStatus;

    @Column(name = "payment_expires_at", nullable = false)
    private Instant paymentExpiresAt;

    @Column(name = "payment_key", length = 200, unique = true)
    private String paymentKey;

    @Column(name = "recovery_attempts", nullable = false)
    private int recoveryAttempts;

    @Column(name = "recovery_started_at")
    private Instant recoveryStartedAt;

    @Column(name = "next_recovery_attempt_at")
    private Instant nextRecoveryAttemptAt;

    @Column(name = "recovery_error_code", length = 32)
    private String recoveryErrorCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "shipment_status", length = 24)
    private ShipmentStatus shipmentStatus;

    @Column(name = "next_shipment_transition_at")
    private Instant nextShipmentTransitionAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "return_status", length = 24)
    private OrderReturnStatus returnStatus;

    @Column(name = "return_reason", length = 500)
    private String returnReason;

    @Column(name = "return_rejection_reason", length = 500)
    private String returnRejectionReason;

    @Column(name = "return_requested_at")
    private Instant returnRequestedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_reason", length = 32)
    private CancellationReason cancellationReason;

    @Column(name = "cancellation_requested_at")
    private Instant cancellationRequestedAt;

    @Column(name = "cancellation_completed_at")
    private Instant cancellationCompletedAt;

    @Column(name = "refund_policy_id", length = 32)
    private String refundPolicyId;

    @Column(name = "refund_point_amount")
    private Long refundPointAmount;

    @Column(name = "refund_toss_amount")
    private Long refundTossAmount;

    @Column(name = "recipient_name", nullable = false, length = 100)
    private String recipientName;

    @Column(nullable = false, length = 30)
    private String phone;

    @Column(name = "postal_code", nullable = false, length = 20)
    private String postalCode;

    @Column(name = "address_line1", nullable = false, length = 255)
    private String addressLine1;

    @Column(name = "address_line2", length = 255)
    private String addressLine2;

    private Order(Member member, GroupBuy groupBuy, Product product, MemberAddress address, String idempotencyKey,
                  Long thumbnailImageId, int quantity, long totalPrice, long pointAmount, Instant now) {
        this.member = member;
        this.groupBuy = groupBuy;
        this.product = product;
        this.orderType = groupBuy == null ? OrderType.DIRECT : OrderType.GROUP_BUY;
        this.idempotencyKey = idempotencyKey;
        this.tossOrderId = "gonggu-" + UUID.randomUUID();
        this.addressId = address.getId();
        this.productName = product.getName();
        this.thumbnailImageId = thumbnailImageId;
        this.unitPrice = groupBuy == null ? product.getSalePrice() : groupBuy.getUnitPrice();
        this.quantity = quantity;
        this.totalPrice = totalPrice;
        this.pointAmount = pointAmount;
        this.tossAmount = totalPrice - pointAmount;
        this.status = OrderStatus.PAYMENT_PENDING;
        this.paymentStatus = PaymentStatus.PENDING;
        this.paymentExpiresAt = now.plusSeconds(600);
        this.recoveryStartedAt = now;
        this.nextRecoveryAttemptAt = paymentExpiresAt;
        this.recipientName = address.getRecipientName();
        this.phone = address.getPhone();
        this.postalCode = address.getPostalCode();
        this.addressLine1 = address.getAddressLine1();
        this.addressLine2 = address.getAddressLine2();
    }

    public static Order create(Member member, GroupBuy groupBuy, MemberAddress address, String idempotencyKey,
                               Long thumbnailImageId, int quantity, long totalPrice, long pointAmount, Instant now) {
        return new Order(member, groupBuy, groupBuy.getProduct(), address, idempotencyKey, thumbnailImageId,
                quantity, totalPrice, pointAmount, now);
    }

    public static Order direct(Member member, Product product, MemberAddress address, String key,
                               Long thumbnailId, int quantity, long total, long points, Instant now) {
        return new Order(member, null, product, address, key, thumbnailId, quantity, total, points, now);
    }

    public boolean isDirect() { return orderType == OrderType.DIRECT; }
    public Long groupBuyId() { return groupBuy == null ? null : groupBuy.getId(); }
    public boolean fulfillmentAllowed() { return isDirect() || groupBuy.getStatus() == GroupBuyStatus.SUCCEEDED; }

    public void markPaid() {
        if (status != OrderStatus.PAYMENT_PENDING || paymentStatus != PaymentStatus.PENDING) {
            throw new IllegalStateException("결제 대기 주문이 아닙니다.");
        }
        status = OrderStatus.PAID;
        paymentStatus = PaymentStatus.PAID;
        clearRecovery();
    }

    public void markPaidWithToss(String paymentKey) {
        if (tossAmount <= 0 || paymentKey == null || paymentKey.isBlank() || paymentKey.length() > 200) {
            throw new IllegalArgumentException("Toss 결제 키가 올바르지 않습니다.");
        }
        markPaid();
        this.paymentKey = paymentKey;
    }

    public void markExpired() {
        if (status != OrderStatus.PAYMENT_PENDING || paymentStatus != PaymentStatus.PENDING) {
            throw new IllegalStateException("결제 대기 주문이 아닙니다.");
        }
        status = OrderStatus.EXPIRED;
        paymentStatus = PaymentStatus.EXPIRED;
        clearRecovery();
    }

    public void cancelPending(Instant now) {
        if (status != OrderStatus.PAYMENT_PENDING || paymentStatus != PaymentStatus.PENDING) {
            throw new IllegalStateException("결제 대기 주문이 아닙니다.");
        }
        recordCancellation(CancellationReason.CUSTOMER_REQUEST, now, false);
        cancellationCompletedAt = now;
        status = OrderStatus.CANCELLED;
        paymentStatus = PaymentStatus.CANCELLED;
        clearRecovery();
    }

    public void requestCancellation(Instant now, CancellationReason reason) {
        if (status != OrderStatus.PAID || paymentStatus != PaymentStatus.PAID) {
            throw new IllegalStateException("결제 완료 주문이 아닙니다.");
        }
        recordCancellation(reason, now, true);
        status = OrderStatus.CANCEL_REQUESTED;
        paymentStatus = PaymentStatus.CANCEL_PENDING;
        scheduleRecovery(now);
    }

    public void completeCancellation(Instant now) {
        if (status != OrderStatus.CANCEL_REQUESTED || paymentStatus != PaymentStatus.CANCEL_PENDING) {
            throw new IllegalStateException("취소 처리 중인 주문이 아닙니다.");
        }
        status = OrderStatus.CANCELLED;
        paymentStatus = PaymentStatus.CANCELLED;
        cancellationCompletedAt = now;
        clearRecovery();
        if (returnStatus == OrderReturnStatus.REFUND_PENDING) {
            returnStatus = OrderReturnStatus.REFUNDED;
            shipmentStatus = ShipmentStatus.RETURNED;
        }
    }

    public boolean canReturn(Instant now) {
        if (!fulfillmentAllowed() || status != OrderStatus.PAID
                || returnStatus != null) return false;
        if (shipmentStatus == ShipmentStatus.IN_TRANSIT) return true;
        return shipmentStatus == ShipmentStatus.DELIVERED && deliveredAt != null
                && !now.isAfter(deliveredAt.plusSeconds(14L * 24 * 60 * 60));
    }

    public void requestReturn(String reason, Instant now) {
        if (!canReturn(now)) throw new IllegalStateException("반품 요청 가능한 주문이 아닙니다.");
        returnReason = normalizeReason(reason);
        returnRequestedAt = now;
        returnStatus = OrderReturnStatus.REQUESTED;
    }

    public void rejectReturn(String reason) {
        if (returnStatus != OrderReturnStatus.REQUESTED) {
            throw new IllegalStateException("심사 대기 중인 반품이 아닙니다.");
        }
        returnRejectionReason = normalizeReason(reason);
        returnStatus = OrderReturnStatus.REJECTED;
    }

    public void approveReturn(Instant now) {
        if (returnStatus != OrderReturnStatus.REQUESTED || status != OrderStatus.PAID
                || paymentStatus != PaymentStatus.PAID) {
            throw new IllegalStateException("심사 대기 중인 결제 주문이 아닙니다.");
        }
        recordCancellation(CancellationReason.RETURN_APPROVED, now, true);
        returnStatus = OrderReturnStatus.REFUND_PENDING;
        status = OrderStatus.CANCEL_REQUESTED;
        paymentStatus = PaymentStatus.CANCEL_PENDING;
        scheduleRecovery(now);
        nextShipmentTransitionAt = null;
    }

    public void recordRecoveryFailure(Instant now, String errorCode) {
        if (status != OrderStatus.PAYMENT_PENDING && status != OrderStatus.CANCEL_REQUESTED) return;
        recoveryAttempts = Math.min(recoveryAttempts + 1, 30);
        long delaySeconds = Math.min(1800L, 30L << Math.min(recoveryAttempts - 1, 6));
        nextRecoveryAttemptAt = now.plusSeconds(delaySeconds);
        recoveryErrorCode = errorCode;
    }

    private void scheduleRecovery(Instant now) {
        recoveryAttempts = 0;
        recoveryErrorCode = null;
        recoveryStartedAt = now;
        nextRecoveryAttemptAt = now;
    }

    private void clearRecovery() {
        recoveryAttempts = 0;
        recoveryErrorCode = null;
        recoveryStartedAt = null;
        nextRecoveryAttemptAt = null;
    }

    private String normalizeReason(String reason) {
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new IllegalArgumentException("반품 사유는 1~500자로 입력해야 합니다.");
        }
        return reason.trim();
    }

    private void recordCancellation(CancellationReason reason, Instant now, boolean paid) {
        cancellationReason = reason;
        cancellationRequestedAt = now;
        refundPolicyId = paid ? "FULL_REFUND_V1" : "NO_PAYMENT_V1";
        refundPointAmount = paid ? pointAmount : 0L;
        refundTossAmount = paid ? tossAmount : 0L;
    }

    public boolean canCancel(Instant now) {
        if (isDirect()) return status == OrderStatus.PAYMENT_PENDING
                || (status == OrderStatus.PAID && shipmentStatus == ShipmentStatus.REQUESTED);
        if (groupBuy.getStatus() == GroupBuyStatus.SUCCEEDED) {
            return status == OrderStatus.PAID && shipmentStatus == ShipmentStatus.REQUESTED;
        }
        return groupBuy.getStatus() == GroupBuyStatus.OPEN && now.isBefore(groupBuy.getEndsAt())
                && (status == OrderStatus.PAYMENT_PENDING || status == OrderStatus.PAID);
    }

    public void requestShipment(Instant now) {
        if (!fulfillmentAllowed() || status != OrderStatus.PAID
                || shipmentStatus != null) {
            throw new IllegalStateException("배송을 시작할 주문이 아닙니다.");
        }
        shipmentStatus = ShipmentStatus.REQUESTED;
        nextShipmentTransitionAt = now.plusSeconds(30);
    }

    public void advanceShipment(Instant now) {
        if (!fulfillmentAllowed() || status != OrderStatus.PAID
                || nextShipmentTransitionAt == null || now.isBefore(nextShipmentTransitionAt)) {
            throw new IllegalStateException("배송 상태를 변경할 수 없습니다.");
        }
        if (shipmentStatus == ShipmentStatus.REQUESTED) {
            Instant due = nextShipmentTransitionAt;
            shipmentStatus = ShipmentStatus.IN_TRANSIT;
            nextShipmentTransitionAt = due.plusSeconds(30);
        } else if (shipmentStatus == ShipmentStatus.IN_TRANSIT) {
            shipmentStatus = ShipmentStatus.DELIVERED;
            deliveredAt = now;
            nextShipmentTransitionAt = null;
        } else {
            throw new IllegalStateException("배송 상태를 변경할 수 없습니다.");
        }
    }

    public void cancelRequestedShipment() {
        if (shipmentStatus != ShipmentStatus.REQUESTED) {
            throw new IllegalStateException("배송 요청 단계가 아닙니다.");
        }
        shipmentStatus = ShipmentStatus.CANCELLED;
        nextShipmentTransitionAt = null;
    }

    public boolean matches(Long groupBuyId, int quantity, long pointAmount, Long addressId) {
        return Objects.equals(groupBuyId(), groupBuyId) && this.quantity == quantity
                && this.pointAmount == pointAmount && this.addressId.equals(addressId);
    }
}
