package com.gonggugonggu.product.dto;

public record ProductUpdateRequest(String name, String description, String category, Long regularPrice) {
}
