package com.gonggugonggu.product.repository;

import com.gonggugonggu.product.domain.ProductImageKind;

public record ProductImageReference(Long id, Long productId, ProductImageKind kind) {
}
