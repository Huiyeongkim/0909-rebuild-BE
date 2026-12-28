package com.gonggugonggu.order.controller;

import com.gonggugonggu.auth.dto.ApiError;
import com.gonggugonggu.groupbuy.exception.GroupBuyNotFoundException;
import com.gonggugonggu.order.service.OrderNotFoundException;
import com.gonggugonggu.payment.TossPaymentException;
import com.gonggugonggu.payment.TossUnavailableException;
import com.gonggugonggu.product.exception.ProductNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {OrderController.class, OperatorOrderController.class,
        AdminOrderRecoveryController.class})
public class OrderExceptionHandler {
    @ExceptionHandler({OrderNotFoundException.class, GroupBuyNotFoundException.class, ProductNotFoundException.class})
    ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("ORDER_NOT_FOUND", "주문을 찾을 수 없습니다."));
    }

    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ApiError> conflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("ORDER_CONFLICT", "주문 상태, 수량 또는 포인트를 확인해 주세요."));
    }

    @ExceptionHandler(TossPaymentException.class)
    ResponseEntity<ApiError> tossRejected() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("TOSS_REJECTED", "Toss 결제를 확인할 수 없습니다."));
    }

    @ExceptionHandler(TossUnavailableException.class)
    ResponseEntity<ApiError> tossUnavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiError("TOSS_UNAVAILABLE", "Toss 결제 상태를 확인할 수 없습니다."));
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class, MissingRequestHeaderException.class})
    ResponseEntity<ApiError> invalid() {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_REQUEST", "주문 입력 값이 올바르지 않습니다."));
    }
}
