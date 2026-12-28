package com.gonggugonggu.order.service;

import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.domain.ShipmentStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.point.service.PurchaseRewardService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class ShipmentProgressService {
    private final OrderRepository orders;
    private final OrderInventory inventory;
    private final PurchaseRewardService rewards;

    public ShipmentProgressService(OrderRepository orders, OrderInventory inventory,
                                   PurchaseRewardService rewards) {
        this.orders = orders;
        this.inventory = inventory;
        this.rewards = rewards;
    }

    @Transactional
    public void advance(Long orderId, Instant now) {
        Order candidate = orders.findById(orderId).orElse(null);
        if (candidate == null) return;
        Order order = inventory.lock(candidate);
        if (!order.fulfillmentAllowed() || order.getStatus() != OrderStatus.PAID
                || order.getNextShipmentTransitionAt() == null
                || now.isBefore(order.getNextShipmentTransitionAt())) return;
        ShipmentStatus previous = order.getShipmentStatus();
        order.advanceShipment(now);
        if (previous == ShipmentStatus.IN_TRANSIT) rewards.credit(order);
        orders.flush();
    }
}
