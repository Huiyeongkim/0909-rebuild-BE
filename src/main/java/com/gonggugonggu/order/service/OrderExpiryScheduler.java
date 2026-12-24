package com.gonggugonggu.order.service;

import com.gonggugonggu.order.domain.PaymentStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class OrderExpiryScheduler {
    private static final Logger log = LoggerFactory.getLogger(OrderExpiryScheduler.class);
    private final OrderRepository orders;
    private final OrderExpiryService expiry;

    public OrderExpiryScheduler(OrderRepository orders, OrderExpiryService expiry) {
        this.orders = orders;
        this.expiry = expiry;
    }

    @Scheduled(initialDelayString = "${app.orders.expiration-initial-delay-ms:30000}",
            fixedDelayString = "${app.orders.expiration-scan-ms:30000}")
    public void expirePendingOrders() {
        Instant now = Instant.now();
        for (Long id : orders.findExpiredIds(PaymentStatus.PENDING, now, PageRequest.of(0, 100))) {
            try {
                expiry.expire(id, now);
            } catch (RuntimeException exception) {
                log.warn("주문 {} 만료 처리 실패: {}", id, exception.getClass().getSimpleName());
            }
        }
    }
}
