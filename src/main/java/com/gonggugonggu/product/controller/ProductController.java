package com.gonggugonggu.product.controller;

import com.gonggugonggu.product.domain.ProductImageKind;
import com.gonggugonggu.product.dto.ProductImageData;
import com.gonggugonggu.product.dto.ProductInventoryRequest;
import com.gonggugonggu.product.dto.ProductImageResponse;
import com.gonggugonggu.product.dto.ProductRequest;
import com.gonggugonggu.product.dto.ProductResponse;
import com.gonggugonggu.product.dto.ProductSaleRequest;
import com.gonggugonggu.product.dto.ProductUpdateRequest;
import com.gonggugonggu.product.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/operator/products")
public class ProductController {
    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ProductResponse> create(Authentication authentication, @Valid @RequestBody ProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(authentication.getName(), request));
    }

    @GetMapping
    public List<ProductResponse> list(Authentication authentication) {
        return service.list(authentication.getName());
    }

    @GetMapping("/{productId}")
    public ProductResponse get(Authentication authentication, @PathVariable Long productId) {
        return service.get(authentication.getName(), productId);
    }

    @PatchMapping("/{productId}")
    public ProductResponse update(Authentication authentication, @PathVariable Long productId,
                                  @RequestBody ProductUpdateRequest request) {
        return service.update(authentication.getName(), productId, request);
    }

    @PatchMapping("/{productId}/inventory")
    public ProductResponse configureStock(Authentication authentication, @PathVariable Long productId,
            @Valid @RequestBody ProductInventoryRequest request) {
        return service.configureStock(authentication.getName(), productId, request.stockQuantity());
    }

    @PatchMapping("/{productId}/sale")
    public ProductResponse configureSale(Authentication authentication, @PathVariable Long productId,
            @Valid @RequestBody ProductSaleRequest request) {
        return service.configureSale(authentication.getName(), productId, request);
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<Void> delete(Authentication authentication, @PathVariable Long productId) {
        service.delete(authentication.getName(), productId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/{productId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ProductImageResponse> upload(Authentication authentication, @PathVariable Long productId,
                                                       @RequestParam ProductImageKind kind,
                                                       @RequestPart MultipartFile file) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.upload(authentication.getName(), productId, kind, file.getBytes()));
    }

    @GetMapping("/{productId}/images/{imageId}")
    public ResponseEntity<byte[]> image(Authentication authentication, @PathVariable Long productId,
                                        @PathVariable Long imageId) {
        ProductImageData data = service.image(authentication.getName(), productId, imageId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(data.mimeType()))
                .cacheControl(CacheControl.noStore())
                .contentLength(data.content().length)
                .body(data.content());
    }

    @DeleteMapping("/{productId}/images/{imageId}")
    public ResponseEntity<Void> deleteImage(Authentication authentication, @PathVariable Long productId,
                                            @PathVariable Long imageId) {
        service.deleteImage(authentication.getName(), productId, imageId);
        return ResponseEntity.noContent().build();
    }
}
