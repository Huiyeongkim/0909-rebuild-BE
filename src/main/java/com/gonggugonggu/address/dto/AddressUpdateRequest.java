package com.gonggugonggu.address.dto;

import jakarta.validation.constraints.Size;

public record AddressUpdateRequest(
        @Size(max = 100) String recipientName,
        @Size(max = 30) String phone,
        @Size(max = 20) String postalCode,
        @Size(max = 255) String addressLine1,
        @Size(max = 255) String addressLine2,
        Boolean isDefault
) {
}
