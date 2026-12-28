package com.gonggugonggu.product.dto;

import com.gonggugonggu.product.domain.Product;
import com.gonggugonggu.product.domain.ProductImageKind;
import com.gonggugonggu.product.repository.ProductImageReference;

import java.time.Instant;
import java.util.List;

public record ProductResponse(Long id, String name, String description, String category, Long regularPrice,
                              String thumbnailUrl, List<String> detailImageUrls,
                              Instant createdAt, Instant updatedAt, Long salePrice, boolean saleEnabled,
                              int stockQuantity, int reservedQuantity, Instant salePublishedAt) {
    public static ProductResponse from(Product product, List<ProductImageReference> images) {
        return from(product, images, false);
    }

    public static ProductResponse from(Product product, List<ProductImageReference> images, boolean publicView) {
        String thumbnailUrl = images.stream()
                .filter(image -> image.kind() == ProductImageKind.THUMBNAIL)
                .findFirst()
                .map(image -> publicView ? "/products/" + product.getId() + "/images/" + image.id() : imageUrl(product.getId(), image.id()))
                .orElse(null);
        List<String> detailImageUrls = images.stream()
                .filter(image -> image.kind() == ProductImageKind.DETAIL)
                .map(image -> publicView ? "/products/" + product.getId() + "/images/" + image.id() : imageUrl(product.getId(), image.id()))
                .toList();
        return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
                product.getCategory(), product.getRegularPrice(), thumbnailUrl, detailImageUrls,
                product.getCreatedAt(), product.getUpdatedAt(), product.getSalePrice(), product.isSaleEnabled(),
                product.getStockQuantity(), product.getReservedQuantity(), product.getSalePublishedAt());
    }

    public static String imageUrl(Long productId, Long imageId) {
        return "/operator/products/" + productId + "/images/" + imageId;
    }
}
