package com.gonggugonggu.order.controller;

import com.gonggugonggu.order.dto.OrderRecoveryResponse;
import com.gonggugonggu.order.service.OrderRecoveryQueryService;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/order-recovery")
public class AdminOrderRecoveryController {
    private final OrderRecoveryQueryService service;

    public AdminOrderRecoveryController(OrderRecoveryQueryService service) {
        this.service = service;
    }

    @GetMapping
    public Page<OrderRecoveryResponse> list(@RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return service.unresolved(page, size);
    }
}
