package com.gonggugonggu.product.dto;

import com.gonggugonggu.product.domain.Product;
import com.gonggugonggu.product.domain.ProductImageKind;
import com.gonggugonggu.product.repository.ProductImageReference;

import java.time.Instant;
import java.util.List;

public record ProductResponse(Long id, String name, String description, String category, Long regularPrice,
                              String thumbnailUrl, List<String> detailImageUrls,
                              Instant createdAt, Instant updatedAt) {
    public static ProductResponse from(Product product, List<ProductImageReference> images) {
        String thumbnailUrl = images.stream()
                .filter(image -> image.kind() == ProductImageKind.THUMBNAIL)
                .findFirst()
                .map(image -> imageUrl(product.getId(), image.id()))
                .orElse(null);
        List<String> detailImageUrls = images.stream()
                .filter(image -> image.kind() == ProductImageKind.DETAIL)
                .map(image -> imageUrl(product.getId(), image.id()))
                .toList();
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
                product.getCategory(), product.getRegularPrice(), thumbnailUrl, detailImageUrls,
                product.getCreatedAt(), product.getUpdatedAt());
    }

    public static String imageUrl(Long productId, Long imageId) {
        return "/operator/products/" + productId + "/images/" + imageId;
    }
}
