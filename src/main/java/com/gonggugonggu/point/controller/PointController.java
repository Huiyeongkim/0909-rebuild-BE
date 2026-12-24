package com.gonggugonggu.point.controller;

import com.gonggugonggu.point.dto.PointBalanceResponse;
import com.gonggugonggu.point.dto.PointTransactionResponse;
import com.gonggugonggu.point.service.PointQueryService;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me")
public class PointController {
    private final PointQueryService service;

    public PointController(PointQueryService service) {
        this.service = service;
    }

    @GetMapping("/points")
    public PointBalanceResponse balance(Authentication authentication) {
        return service.balance(authentication.getName());
    }

    @GetMapping("/point-transactions")
    public Page<PointTransactionResponse> transactions(Authentication authentication,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return service.transactions(authentication.getName(), page, size);
    }
}
