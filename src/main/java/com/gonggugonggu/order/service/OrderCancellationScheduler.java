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
    private final OrderRecoveryFailureService failures;

    public OrderCancellationScheduler(OrderRepository orders, OrderCancellationService cancellation,
                                      OrderRecoveryFailureService failures) {
        this.orders = orders;
        this.cancellation = cancellation;
        this.failures = failures;
    }

    @Scheduled(initialDelayString = "${app.orders.cancellation-initial-delay-ms:30000}",
            fixedDelayString = "${app.orders.cancellation-scan-ms:30000}")
    public void retryCancellations() {
        for (Long id : orders.findDueRecoveryIds(OrderStatus.CANCEL_REQUESTED,
                java.time.Instant.now(), PageRequest.of(0, 100))) {
            try {
                cancellation.retry(id);
            } catch (RuntimeException exception) {
                log.warn("주문 {} 취소 처리 실패: {}", id, exception.getClass().getSimpleName());
                failures.record(id, OrderStatus.CANCEL_REQUESTED, exception, java.time.Instant.now());
            }
        }
    }
}
