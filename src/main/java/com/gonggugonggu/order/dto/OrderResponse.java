package com.gonggugonggu.order.dto;

import com.gonggugonggu.order.domain.CancellationReason;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderReturnStatus;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.domain.OrderType;
import com.gonggugonggu.order.domain.PaymentStatus;
import com.gonggugonggu.order.domain.ShipmentStatus;

import java.time.Instant;

public record OrderResponse(Long id, Long groupBuyId, Long productId, OrderType orderType, String productName, String productThumbnailUrl,
                            long unitPrice, int quantity, long totalPrice, long pointAmount,
                            long tossAmount, String tossOrderId, OrderStatus status,
                            PaymentStatus paymentStatus, Instant paymentExpiresAt, boolean cancellable,
                            ShipmentStatus shipmentStatus, Instant nextShipmentTransitionAt,
                            Instant deliveredAt, boolean returnable, OrderReturnStatus returnStatus,
                            String returnReason, String returnRejectionReason, Instant returnRequestedAt,
                            CancellationReason cancellationReason, Instant cancellationRequestedAt,
                            Instant cancellationCompletedAt, String refundPolicyId,
                            Long refundPointAmount, Long refundTossAmount,
                            ShippingAddressResponse shippingAddress, Instant createdAt, Instant updatedAt) {
    public static OrderResponse from(Order order) {
        String thumbnailUrl = order.getThumbnailImageId() == null ? null
                : order.isDirect() ? "/products/" + order.getProduct().getId() + "/images/" + order.getThumbnailImageId()
                : "/group-buys/" + order.groupBuyId() + "/images/" + order.getThumbnailImageId();
        return new OrderResponse(order.getId(), order.groupBuyId(), order.getProduct().getId(), order.getOrderType(), order.getProductName(),
                thumbnailUrl, order.getUnitPrice(), order.getQuantity(), order.getTotalPrice(),
                order.getPointAmount(), order.getTossAmount(), order.getTossOrderId(),
                order.getStatus(), order.getPaymentStatus(), order.getPaymentExpiresAt(),
                order.canCancel(Instant.now()),
                order.getShipmentStatus(), order.getNextShipmentTransitionAt(),
                order.getDeliveredAt(), order.canReturn(Instant.now()), order.getReturnStatus(),
                order.getReturnReason(), order.getReturnRejectionReason(), order.getReturnRequestedAt(),
                order.getCancellationReason(), order.getCancellationRequestedAt(),
                order.getCancellationCompletedAt(), order.getRefundPolicyId(),
                order.getRefundPointAmount(), order.getRefundTossAmount(),
                ShippingAddressResponse.from(order),
                order.getCreatedAt(), order.getUpdatedAt());
    }
}
