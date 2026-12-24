package com.gonggugonggu.groupbuy.service;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class GroupBuyClosingService {
    private final GroupBuyRepository groupBuys;
    private final OrderRepository orders;

    public GroupBuyClosingService(GroupBuyRepository groupBuys, OrderRepository orders) {
        this.groupBuys = groupBuys;
        this.orders = orders;
    }

    @Transactional
    public void process(Long groupBuyId, Instant now) {
        GroupBuy groupBuy = groupBuys.findWithLockById(groupBuyId).orElse(null);
        if (groupBuy == null) return;
        if (groupBuy.getStatus() == GroupBuyStatus.OPEN) {
            if (now.isBefore(groupBuy.getEndsAt())) return;
            groupBuy.startClosing(now);
        }
        if (groupBuy.getStatus() != GroupBuyStatus.CLOSING
                || orders.countByGroupBuyIdAndStatus(groupBuyId, OrderStatus.PAYMENT_PENDING) > 0) return;
        groupBuy.finishClosing();
        if (groupBuy.getStatus() == GroupBuyStatus.SUCCEEDED) {
            for (var order : orders.findByGroupBuyIdAndStatus(groupBuyId, OrderStatus.PAID)) {
                order.requestShipment(now);
            }
        }
    }
}
