package com.gonggugonggu.notification.controller;

import com.gonggugonggu.auth.dto.ApiError;
import com.gonggugonggu.notification.service.NotificationNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = OperatorNotificationController.class)
public class NotificationExceptionHandler {
    @ExceptionHandler(NotificationNotFoundException.class)
    ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(404).body(new ApiError("NOTIFICATION_NOT_FOUND", "알림을 찾을 수 없습니다."));
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> invalid() {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_REQUEST", "알림 조회 조건이 올바르지 않습니다."));
    }
}
