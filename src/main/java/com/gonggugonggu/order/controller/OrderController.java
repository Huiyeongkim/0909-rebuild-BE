package com.gonggugonggu.order.controller;

import com.gonggugonggu.order.dto.OrderRequest;
import com.gonggugonggu.order.dto.OrderResponse;
import com.gonggugonggu.order.dto.OrderReturnReasonRequest;
import com.gonggugonggu.order.service.OrderCancellationService;
import com.gonggugonggu.order.service.OrderReturnService;
import com.gonggugonggu.order.service.OrderService;
import com.gonggugonggu.payment.TossConfirmationRequest;
import com.gonggugonggu.payment.TossConfirmationService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OrderController {
    private final OrderService service;
    private final TossConfirmationService toss;
    private final OrderCancellationService cancellation;
    private final OrderReturnService returns;

    public OrderController(OrderService service, TossConfirmationService toss,
                           OrderCancellationService cancellation, OrderReturnService returns) {
        this.service = service;
        this.toss = toss;
        this.cancellation = cancellation;
        this.returns = returns;
    }

    @PostMapping("/group-buys/{groupBuyId}/orders")
    public ResponseEntity<OrderResponse> create(Authentication authentication, @PathVariable Long groupBuyId,
                                                @RequestHeader("X-Idempotency-Key") String key,
                                                @Valid @RequestBody OrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(authentication.getName(), groupBuyId, key, request));
    }

    @PostMapping("/products/{productId}/orders")
    public ResponseEntity<OrderResponse> createDirect(Authentication authentication, @PathVariable Long productId,
            @RequestHeader("X-Idempotency-Key") String key, @Valid @RequestBody OrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createDirect(authentication.getName(), productId, key, request));
    }

    @GetMapping("/me/orders")
    public Page<OrderResponse> mine(Authentication authentication, @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return service.listMine(authentication.getName(), page, size);
    }

    @GetMapping("/orders/{orderId}")
    public OrderResponse get(Authentication authentication, @PathVariable Long orderId) {
        return service.getMine(authentication.getName(), orderId);
    }

    @PostMapping("/orders/{orderId}/toss-confirmation")
    public OrderResponse confirm(Authentication authentication, @PathVariable Long orderId,
                                 @Valid @RequestBody TossConfirmationRequest request) {
        return toss.confirm(authentication.getName(), orderId, request);
    }

    @PostMapping("/orders/{orderId}/return")
    public OrderResponse requestReturn(Authentication authentication, @PathVariable Long orderId,
                                       @Valid @RequestBody OrderReturnReasonRequest request) {
        return returns.request(authentication.getName(), orderId, request.reason());
    }

    @PostMapping("/orders/{orderId}/cancellation")
    public OrderResponse cancel(Authentication authentication, @PathVariable Long orderId) {
        return cancellation.request(authentication.getName(), orderId);
    }
}
