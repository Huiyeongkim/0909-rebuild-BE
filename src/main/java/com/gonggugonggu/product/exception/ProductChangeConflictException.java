package com.gonggugonggu.product.exception;

public class ProductChangeConflictException extends RuntimeException {
    public ProductChangeConflictException(String message) {
        super(message);
    }
}
