package com.gonggugonggu.order.dto;

import com.gonggugonggu.order.domain.Order;

public record ShippingAddressResponse(String recipientName, String phone, String postalCode,
                                      String addressLine1, String addressLine2) {
    public static ShippingAddressResponse from(Order order) {
        return new ShippingAddressResponse(order.getRecipientName(), order.getPhone(),
                order.getPostalCode(), order.getAddressLine1(), order.getAddressLine2());
    }
}
