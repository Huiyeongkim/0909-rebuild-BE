package com.gonggugonggu.order.service;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class ShipmentProgressService {
    private final OrderRepository orders;
    private final GroupBuyRepository groupBuys;

    public ShipmentProgressService(OrderRepository orders, GroupBuyRepository groupBuys) {
        this.orders = orders;
        this.groupBuys = groupBuys;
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
        order.advanceShipment(now);
        orders.flush();
    }
}
