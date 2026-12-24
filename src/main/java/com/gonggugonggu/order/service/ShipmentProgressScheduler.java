package com.gonggugonggu.order.service;

import com.gonggugonggu.order.domain.ShipmentStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class ShipmentProgressScheduler {
    private static final Logger log = LoggerFactory.getLogger(ShipmentProgressScheduler.class);
    private final OrderRepository orders;
    private final ShipmentProgressService shipping;

    public ShipmentProgressScheduler(OrderRepository orders, ShipmentProgressService shipping) {
        this.orders = orders;
        this.shipping = shipping;
    }

    @Scheduled(initialDelayString = "${app.shipments.initial-delay-ms:5000}",
            fixedDelayString = "${app.shipments.scan-ms:5000}")
    public void advanceDueShipments() {
        Instant now = Instant.now();
        for (Long id : orders.findDueShipmentIds(List.of(ShipmentStatus.REQUESTED,
                ShipmentStatus.IN_TRANSIT), now, PageRequest.of(0, 100))) {
            try {
                shipping.advance(id, now);
            } catch (RuntimeException exception) {
                log.warn("주문 {} 가상 배송 진행 실패: {}", id, exception.getClass().getSimpleName());
            }
        }
    }
}
