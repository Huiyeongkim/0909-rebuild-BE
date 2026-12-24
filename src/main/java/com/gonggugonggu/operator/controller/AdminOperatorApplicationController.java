package com.gonggugonggu.operator.controller;

import com.gonggugonggu.operator.dto.OperatorApplicationResponse;
import com.gonggugonggu.operator.dto.OperatorApplicationRejectionRequest;
import com.gonggugonggu.operator.service.OperatorApplicationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/operator-applications")
public class AdminOperatorApplicationController {
    private final OperatorApplicationService service;

    public AdminOperatorApplicationController(OperatorApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<OperatorApplicationResponse> list() {
        return service.list();
    }

    @PostMapping("/{applicationId}/approval")
    public OperatorApplicationResponse approve(@PathVariable Long applicationId) {
        return service.approve(applicationId);
    }

    @PostMapping("/{applicationId}/rejection")
    public OperatorApplicationResponse reject(@PathVariable Long applicationId,
                                              @Valid @RequestBody OperatorApplicationRejectionRequest request) {
        return service.reject(applicationId, request.reason());
    }
}
