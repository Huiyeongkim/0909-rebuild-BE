package com.gonggugonggu.product.controller;
import com.gonggugonggu.product.dto.ProductResponse;
import com.gonggugonggu.product.dto.ProductSaleStatus;
import com.gonggugonggu.product.service.ProductService;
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
@RequestMapping("/products")
public class PublicProductController {
    private final ProductService products;
    public PublicProductController(ProductService products) { this.products = products; }
    @GetMapping
    public Page<ProductResponse> list(@RequestParam(defaultValue="0") int page,
                                      @RequestParam(defaultValue="20") int size,
                                      @RequestParam(required=false) ProductSaleStatus saleStatus) {
        return products.listPublished(page, size, saleStatus);
    }
    @GetMapping("/{id}")
    public ProductResponse detail(@PathVariable Long id) { return products.getPublished(id); }
    @GetMapping("/{id}/images/{imageId}")
    public ResponseEntity<byte[]> image(@PathVariable Long id, @PathVariable Long imageId) {
        var data = products.publicImage(id, imageId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(data.mimeType()))
                .cacheControl(CacheControl.noStore()).contentLength(data.content().length).body(data.content());
    }
}
