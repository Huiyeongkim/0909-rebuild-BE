package com.gonggugonggu.order.service;

import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OrderCancellationScheduler {
    private static final Logger log = LoggerFactory.getLogger(OrderCancellationScheduler.class);
    private final OrderRepository orders;
    private final OrderCancellationService cancellation;

    public OrderCancellationScheduler(OrderRepository orders, OrderCancellationService cancellation) {
        this.orders = orders;
        this.cancellation = cancellation;
    }

    @Scheduled(initialDelayString = "${app.orders.cancellation-initial-delay-ms:30000}",
            fixedDelayString = "${app.orders.cancellation-scan-ms:30000}")
    public void retryCancellations() {
        for (Long id : orders.findIdsByStatus(OrderStatus.CANCEL_REQUESTED, PageRequest.of(0, 100))) {
            try {
                cancellation.retry(id);
            } catch (RuntimeException exception) {
                log.warn("주문 {} 취소 처리 실패: {}", id, exception.getClass().getSimpleName());
            }
        }
    }
}
