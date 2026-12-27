package com.gonggugonggu.groupbuy.controller;

import com.gonggugonggu.groupbuy.dto.GroupBuyRequest;
import com.gonggugonggu.groupbuy.dto.GroupBuyResponse;
import com.gonggugonggu.groupbuy.dto.GroupBuyUpdateRequest;
import com.gonggugonggu.groupbuy.service.GroupBuyService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/operator/group-buys")
public class OperatorGroupBuyController {
    private final GroupBuyService service;

    public OperatorGroupBuyController(GroupBuyService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<GroupBuyResponse> create(Authentication authentication,
                                                   @Valid @RequestBody GroupBuyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(authentication.getName(), request));
    }

    @GetMapping
    public List<GroupBuyResponse> list(Authentication authentication) {
        return service.listOwned(authentication.getName());
    }

    @GetMapping("/{groupBuyId}")
    public GroupBuyResponse get(Authentication authentication, @PathVariable Long groupBuyId) {
        return service.getOwned(authentication.getName(), groupBuyId);
    }

    @PatchMapping("/{groupBuyId}")
    public GroupBuyResponse update(Authentication authentication, @PathVariable Long groupBuyId,
                                   @Valid @RequestBody GroupBuyUpdateRequest request) {
        return service.update(authentication.getName(), groupBuyId, request);
    }

    @PostMapping("/{groupBuyId}/open")
    public GroupBuyResponse open(Authentication authentication, @PathVariable Long groupBuyId) {
        return service.open(authentication.getName(), groupBuyId);
    }

    @PostMapping("/{groupBuyId}/schedule")
    public GroupBuyResponse schedule(Authentication authentication, @PathVariable Long groupBuyId) {
        return service.schedule(authentication.getName(), groupBuyId);
    }

    @DeleteMapping("/{groupBuyId}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable Long groupBuyId) {
        service.delete(authentication.getName(), groupBuyId);
        return ResponseEntity.noContent().build();
    }
}
