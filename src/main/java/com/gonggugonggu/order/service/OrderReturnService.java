package com.gonggugonggu.order.service;

import com.gonggugonggu.groupbuy.domain.GroupBuy;
import com.gonggugonggu.groupbuy.exception.GroupBuyNotFoundException;
import com.gonggugonggu.groupbuy.repository.GroupBuyRepository;
import com.gonggugonggu.member.domain.Member;
import com.gonggugonggu.member.repository.MemberRepository;
import com.gonggugonggu.order.domain.Order;
import com.gonggugonggu.order.dto.OrderResponse;
import com.gonggugonggu.order.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class OrderReturnService {
    private final OrderRepository orders;
    private final GroupBuyRepository groupBuys;
    private final MemberRepository members;
    private final OrderCancellationService cancellation;

    public OrderReturnService(OrderRepository orders, GroupBuyRepository groupBuys,
                              MemberRepository members, OrderCancellationService cancellation) {
        this.orders = orders;
        this.groupBuys = groupBuys;
        this.members = members;
        this.cancellation = cancellation;
    }

    @Transactional
    public OrderResponse request(String email, Long orderId, String reason) {
        Long groupBuyId = orders.findGroupBuyIdByIdAndMemberEmail(orderId, email)
                .orElseThrow(OrderNotFoundException::new);
        groupBuys.findWithLockById(groupBuyId).orElseThrow();
        Order order = orders.findWithLockById(orderId).orElseThrow(OrderNotFoundException::new);
        order.requestReturn(reason, Instant.now());
        orders.flush();
        return OrderResponse.from(order);
    }

    @Transactional
    public OrderResponse reject(String email, Long groupBuyId, Long orderId, String reason) {
        Order order = ownedLockedOrder(email, groupBuyId, orderId);
        order.rejectReturn(reason);
        orders.flush();
        return OrderResponse.from(order);
    }

    @Transactional
    public OrderResponse approve(String email, Long groupBuyId, Long orderId) {
        Order order = ownedLockedOrder(email, groupBuyId, orderId);
        GroupBuy groupBuy = order.getGroupBuy();
        order.approveReturn(Instant.now());
        cancellation.decreasePaidQuantity(groupBuy, order.getQuantity());
        if (order.getTossAmount() == 0) {
            Member member = members.findWithLockByEmail(order.getMember().getEmail()).orElseThrow();
            cancellation.complete(order, member);
        }
        orders.flush();
        return OrderResponse.from(order);
    }

    private Order ownedLockedOrder(String email, Long groupBuyId, Long orderId) {
        groupBuys.findOwnedWithLock(groupBuyId, email).orElseThrow(GroupBuyNotFoundException::new);
        Order order = orders.findWithLockById(orderId).orElseThrow(OrderNotFoundException::new);
        if (!order.getGroupBuy().getId().equals(groupBuyId)) throw new OrderNotFoundException();
        return order;
    }
}
