package com.gonggugonggu.operator.controller;

import com.gonggugonggu.auth.dto.ApiError;
import com.gonggugonggu.operator.exception.OperatorApplicationConflictException;
import com.gonggugonggu.operator.exception.OperatorApplicationNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = {OperatorApplicationController.class,
        AdminOperatorApplicationController.class})
public class OperatorApplicationExceptionHandler {
    @ExceptionHandler(OperatorApplicationConflictException.class)
    ResponseEntity<ApiError> conflict(OperatorApplicationConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(exception.getCode(), exception.getMessage()));
    }

    @ExceptionHandler(OperatorApplicationNotFoundException.class)
    ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("OPERATOR_APPLICATION_NOT_FOUND", "운영자 신청을 찾을 수 없습니다."));
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class, IllegalArgumentException.class})
    ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new ApiError("INVALID_REQUEST", "요청 값이 올바르지 않습니다."));
    }
}
