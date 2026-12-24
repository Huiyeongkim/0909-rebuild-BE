package com.gonggugonggu.order.dto;

import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.domain.PaymentStatus;

import java.time.Instant;

public record OrderResponse(Long id, Long groupBuyId, String productName, String productThumbnailUrl,
                            long unitPrice, int quantity, long totalPrice, long pointAmount,
                            long tossAmount, String tossOrderId, OrderStatus status,
                            PaymentStatus paymentStatus, Instant paymentExpiresAt, boolean cancellable,
                            String shipmentStatus, Instant nextShipmentTransitionAt,
                            ShippingAddressResponse shippingAddress, Instant createdAt, Instant updatedAt) {
    public static OrderResponse from(Order order) {
        String thumbnailUrl = order.getThumbnailImageId() == null ? null
                : "/group-buys/" + order.getGroupBuy().getId()
                + "/images/" + order.getThumbnailImageId();
        return new OrderResponse(order.getId(), order.getGroupBuy().getId(), order.getProductName(),
                thumbnailUrl, order.getUnitPrice(), order.getQuantity(), order.getTotalPrice(),
                order.getPointAmount(), order.getTossAmount(), order.getTossOrderId(),
                order.getStatus(), order.getPaymentStatus(), order.getPaymentExpiresAt(),
                order.canCancel(Instant.now()),
                null, null, ShippingAddressResponse.from(order),
                order.getCreatedAt(), order.getUpdatedAt());
    }
}
