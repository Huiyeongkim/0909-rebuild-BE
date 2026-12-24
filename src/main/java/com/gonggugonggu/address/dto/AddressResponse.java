package com.gonggugonggu.address.dto;

import com.gonggugonggu.address.domain.MemberAddress;

import java.time.Instant;

public record AddressResponse(Long id, String recipientName, String phone, String postalCode,
                              String addressLine1, String addressLine2, boolean isDefault,
                              Instant createdAt, Instant updatedAt) {
    public static AddressResponse from(MemberAddress address) {
        return new AddressResponse(address.getId(), address.getRecipientName(), address.getPhone(),
                address.getPostalCode(), address.getAddressLine1(), address.getAddressLine2(),
                address.isDefaultAddress(), address.getCreatedAt(), address.getUpdatedAt());
    }
}
