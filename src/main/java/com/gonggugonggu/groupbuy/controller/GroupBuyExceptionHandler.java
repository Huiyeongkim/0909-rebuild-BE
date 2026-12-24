package com.gonggugonggu.groupbuy.controller;

import com.gonggugonggu.auth.dto.ApiError;
import com.gonggugonggu.groupbuy.exception.GroupBuyNotFoundException;
import com.gonggugonggu.product.exception.ProductNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {OperatorGroupBuyController.class, PublicGroupBuyController.class})
public class GroupBuyExceptionHandler {
    @ExceptionHandler(GroupBuyNotFoundException.class)
    ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("GROUP_BUY_NOT_FOUND", "공동구매를 찾을 수 없습니다."));
    }

    @ExceptionHandler(ProductNotFoundException.class)
    ResponseEntity<ApiError> productNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다."));
    }

    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ApiError> conflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("GROUP_BUY_CONFLICT", "공동구매 상태나 모집 기간을 확인해 주세요."));
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_REQUEST", "요청 값이 올바르지 않습니다."));
    }
}
