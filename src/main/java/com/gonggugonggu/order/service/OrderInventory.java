package com.gonggugonggu.order.service;

import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.repository.OrderRepository;
import com.gonggugonggu.product.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Called inside the caller's transaction: sale target, then order, then member. */
@Component
public class OrderInventory {
    private final ProductRepository products;
    private final GroupBuyRepository groupBuys;
    private final OrderRepository orders;
    private final EntityManager entities;

    public OrderInventory(ProductRepository products, GroupBuyRepository groupBuys,
                          OrderRepository orders, EntityManager entities) {
        this.products = products;
        this.groupBuys = groupBuys;
        this.orders = orders;
        this.entities = entities;
    }

    public Order lock(Order candidate) {
        Object target = candidate.isDirect()
                ? products.findWithLockById(candidate.getProduct().getId()).orElseThrow()
                : groupBuys.findWithLockById(candidate.getGroupBuy().getId()).orElseThrow();
        entities.refresh(target, LockModeType.PESSIMISTIC_WRITE);
        Order order = orders.findWithLockById(candidate.getId()).orElseThrow(OrderNotFoundException::new);
        entities.refresh(order, LockModeType.PESSIMISTIC_WRITE);
        return order;
    }

    public void release(Order order) {
        if (order.isDirect()) order.getProduct().releaseReservation(order.getQuantity());
        else order.getGroupBuy().releaseReservation(order.getQuantity());
    }

    public void confirm(Order order) {
        if (order.isDirect()) order.getProduct().confirmReservation(order.getQuantity());
        else order.getGroupBuy().confirmReservation(order.getQuantity());
    }

    public void cancelPaid(Order order) {
        if (order.isDirect()) {
            order.getProduct().restoreStock(order.getQuantity());
        } else {
            if (groupBuys.decreasePaidQuantityIfEnough(order.groupBuyId(), order.getQuantity(), Instant.now()) != 1)
                throw new IllegalStateException("결제 완료 수량이 올바르지 않습니다.");
            entities.refresh(order.getGroupBuy());
        }
    }
}
