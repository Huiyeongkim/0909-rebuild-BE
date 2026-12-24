package com.gonggugonggu.product.dto;

import com.gonggugonggu.product.domain.ProductImage;
import com.gonggugonggu.product.domain.ProductImageKind;

public record ProductImageResponse(Long id, Long productId, ProductImageKind kind,
                                   String mimeType, long sizeBytes, String url) {
    public static ProductImageResponse from(ProductImage image) {
        Long productId = image.getProduct().getId();
        return new ProductImageResponse(image.getId(), productId, image.getKind(),
                image.getMimeType(), image.getSizeBytes(), ProductResponse.imageUrl(productId, image.getId()));
    }
}
