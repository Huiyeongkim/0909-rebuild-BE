package com.gonggugonggu.order.service;

import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.payment.TossPaymentException;
import com.gonggugonggu.payment.TossUnavailableException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class OrderRecoveryFailureService {
    private final OrderRepository orders;

    public OrderRecoveryFailureService(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional
    public void record(Long orderId, OrderStatus expectedStatus, RuntimeException failure, Instant now) {
        Order order = orders.findWithLockById(orderId).orElse(null);
        if (order == null || order.getStatus() != expectedStatus) return;
        String code = failure instanceof TossUnavailableException ? "REMOTE_UNAVAILABLE"
                : failure instanceof TossPaymentException ? "REMOTE_STATE_CONFLICT" : "PROCESSING_ERROR";
        order.recordRecoveryFailure(now, code);
    }
}
