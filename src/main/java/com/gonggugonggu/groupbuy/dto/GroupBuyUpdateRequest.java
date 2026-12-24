package com.gonggugonggu.groupbuy.dto;

import java.time.Instant;

public record GroupBuyUpdateRequest(String title, Long unitPrice, Integer targetQuantity,
                                    Integer maxQuantity, Instant startsAt, Instant endsAt) {
}
