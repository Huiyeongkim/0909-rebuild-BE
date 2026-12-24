package com.gonggugonggu.order.service;

import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.dto.OrderRecoveryResponse;
import com.gonggugonggu.order.repository.OrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class OrderRecoveryQueryService {
    private final OrderRepository orders;

    public OrderRecoveryQueryService(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public Page<OrderRecoveryResponse> unresolved(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new IllegalArgumentException("페이지 조건이 올바르지 않습니다.");
        }
        Instant now = Instant.now();
        return orders.findUnresolved(OrderStatus.CANCEL_REQUESTED, OrderStatus.PAYMENT_PENDING,
                now, PageRequest.of(page, size,
                        Sort.by(Sort.Order.asc("recoveryStartedAt"), Sort.Order.asc("id"))))
                .map(order -> OrderRecoveryResponse.from(order, now));
    }
}
