package com.gonggugonggu.order.controller;

import com.gonggugonggu.order.domain.OrderStatus;
import com.gonggugonggu.order.dto.OrderResponse;
import com.gonggugonggu.order.dto.OrderReturnReasonRequest;
import com.gonggugonggu.order.dto.RefundExclusionResponse;
import com.gonggugonggu.order.dto.SettlementCandidateResponse;
import com.gonggugonggu.order.service.OrderReturnService;
import com.gonggugonggu.order.service.OrderService;
import com.gonggugonggu.order.service.SettlementCandidateService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/operator/group-buys/{groupBuyId}/orders", "/operator/direct-orders"})
public class OperatorOrderController {
    private final OrderService service;
    private final OrderReturnService returns;
    private final SettlementCandidateService settlementCandidates;

    public OperatorOrderController(OrderService service, OrderReturnService returns,
                                   SettlementCandidateService settlementCandidates) {
        this.service = service;
        this.returns = returns;
        this.settlementCandidates = settlementCandidates;
    }

    @GetMapping
    public Page<OrderResponse> list(Authentication authentication, @PathVariable(required = false) Long groupBuyId,
                                    @RequestParam(required = false) Long orderId,
                                    @RequestParam(required = false) OrderStatus status,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return service.listOwned(authentication.getName(), groupBuyId, orderId, status, page, size);
    }

    @GetMapping("/settlement-candidates")
    public Page<SettlementCandidateResponse> settlementCandidates(Authentication authentication,
            @PathVariable(required = false) Long groupBuyId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return settlementCandidates.list(authentication.getName(), groupBuyId, page, size);
    }

    @GetMapping("/refund-exclusions")
    public Page<RefundExclusionResponse> refundExclusions(Authentication authentication,
            @PathVariable(required = false) Long groupBuyId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return settlementCandidates.listRefundExclusions(authentication.getName(), groupBuyId, page, size);
    }

    @PostMapping("/{orderId}/return/approval")
    public OrderResponse approveReturn(Authentication authentication, @PathVariable(required = false) Long groupBuyId,
                                       @PathVariable Long orderId) {
        return returns.approve(authentication.getName(), groupBuyId, orderId);
    }

    @PostMapping("/{orderId}/return/rejection")
    public OrderResponse rejectReturn(Authentication authentication, @PathVariable(required = false) Long groupBuyId,
                                      @PathVariable Long orderId,
                                      @Valid @RequestBody OrderReturnReasonRequest request) {
        return returns.reject(authentication.getName(), groupBuyId, orderId, request.reason());
    }
}
