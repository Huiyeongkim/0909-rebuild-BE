package com.gonggugonggu.groupbuy.controller;

import com.gonggugonggu.groupbuy.domain.GroupBuyStatus;
import com.gonggugonggu.groupbuy.dto.GroupBuyResponse;
import com.gonggugonggu.groupbuy.dto.GroupBuyPhase;
import com.gonggugonggu.groupbuy.service.GroupBuyService;
import com.gonggugonggu.product.dto.ProductImageData;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/group-buys")
public class PublicGroupBuyController {
    private final GroupBuyService service;

    public PublicGroupBuyController(GroupBuyService service) {
        this.service = service;
    }

    @GetMapping
    public Page<GroupBuyResponse> search(@RequestParam(required = false) String q,
                                         @RequestParam(required = false) GroupBuyStatus status,
                                         @RequestParam(required = false) Long productId,
                                         @RequestParam(required = false) GroupBuyPhase phase,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return service.search(q, status, productId, phase, page, size);
    }

    @GetMapping("/{groupBuyId}")
    public GroupBuyResponse get(@PathVariable Long groupBuyId) {
        return service.getPublished(groupBuyId);
    }

    @GetMapping("/{groupBuyId}/images/{imageId}")
    public ResponseEntity<byte[]> image(@PathVariable Long groupBuyId, @PathVariable Long imageId) {
        ProductImageData data = service.publicImage(groupBuyId, imageId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(data.mimeType()))
                .cacheControl(CacheControl.noStore()).contentLength(data.content().length)
                .body(data.content());
    }
}
