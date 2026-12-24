package com.gonggugonggu.order.service;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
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
    private final GroupBuyRepository groupBuys;
    private final PurchaseRewardService rewards;

    public ShipmentProgressService(OrderRepository orders, GroupBuyRepository groupBuys,
                                   PurchaseRewardService rewards) {
        this.orders = orders;
        this.groupBuys = groupBuys;
        this.rewards = rewards;
    }

    @Transactional
    public void advance(Long orderId, Instant now) {
        Order candidate = orders.findById(orderId).orElse(null);
        if (candidate == null) return;
        GroupBuy groupBuy = groupBuys.findWithLockById(candidate.getGroupBuy().getId()).orElseThrow();
        Order order = orders.findWithLockById(orderId).orElseThrow();
        if (groupBuy.getStatus() != GroupBuyStatus.SUCCEEDED || order.getStatus() != OrderStatus.PAID
                || order.getNextShipmentTransitionAt() == null
                || now.isBefore(order.getNextShipmentTransitionAt())) return;
        ShipmentStatus previous = order.getShipmentStatus();
        order.advanceShipment(now);
        if (previous == ShipmentStatus.IN_TRANSIT) rewards.credit(order);
        orders.flush();
    }
}
