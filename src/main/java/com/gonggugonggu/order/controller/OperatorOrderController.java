package com.gonggugonggu.order.controller;

import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.dto.OrderResponse;
import com.gonggugonggu.order.service.OrderService;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/operator/group-buys/{groupBuyId}/orders")
public class OperatorOrderController {
    private final OrderService service;

    public OperatorOrderController(OrderService service) {
        this.service = service;
    }

    @GetMapping
    public Page<OrderResponse> list(Authentication authentication, @PathVariable Long groupBuyId,
                                    @RequestParam(required = false) Long orderId,
                                    @RequestParam(required = false) OrderStatus status,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return service.listOwned(authentication.getName(), groupBuyId, orderId, status, page, size);
    }
}
