package com.gonggugonggu.operator.controller;

import com.gonggugonggu.operator.dto.OperatorApplicationResponse;
import com.gonggugonggu.operator.service.OperatorApplicationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/operator-applications")
public class OperatorApplicationController {
    private final OperatorApplicationService service;

    public OperatorApplicationController(OperatorApplicationService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<OperatorApplicationResponse> apply(Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.apply(authentication.getName()));
    }

    @GetMapping("/me")
    public OperatorApplicationResponse mine(Authentication authentication) {
        return service.mine(authentication.getName());
    }

    @GetMapping("/me/history")
    public List<OperatorApplicationResponse> mineHistory(Authentication authentication) {
        return service.mineHistory(authentication.getName());
    }
}
