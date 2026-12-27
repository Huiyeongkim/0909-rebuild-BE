package com.gonggugonggu.product.controller;

import com.gonggugonggu.auth.dto.ApiError;
import com.gonggugonggu.product.exception.ProductImageNotFoundException;
import com.gonggugonggu.product.exception.ProductChangeConflictException;
import com.gonggugonggu.product.exception.ProductNotFoundException;
import com.gonggugonggu.product.exception.ThumbnailAlreadyExistsException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice(assignableTypes = ProductController.class)
public class ProductExceptionHandler {
    @ExceptionHandler(ProductNotFoundException.class)
    ResponseEntity<ApiError> productNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다."));
    }

    @ExceptionHandler(ProductImageNotFoundException.class)
    ResponseEntity<ApiError> imageNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("PRODUCT_IMAGE_NOT_FOUND", "이미지를 찾을 수 없습니다."));
    }

    @ExceptionHandler(ThumbnailAlreadyExistsException.class)
    ResponseEntity<ApiError> thumbnailAlreadyExists() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("THUMBNAIL_ALREADY_EXISTS", "대표 이미지가 이미 있습니다."));
    }

    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ApiError> publishedProduct() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("PRODUCT_PUBLISHED", "공개된 공동구매에 연결된 상품은 수정할 수 없습니다."));
    }

    @ExceptionHandler(ProductChangeConflictException.class)
    ResponseEntity<ApiError> productChangeConflict(ProductChangeConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("PRODUCT_CHANGE_CONFLICT", exception.getMessage()));
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestPartException.class})
    ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new ApiError("INVALID_REQUEST", "요청 값이 올바르지 않습니다."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiError> fileTooLarge() {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(new ApiError("IMAGE_TOO_LARGE", "이미지는 5MB 이하만 업로드할 수 있습니다."));
    }
}
