package com.gonggugonggu.auth.controller;

import com.gonggugonggu.auth.dto.ApiError;
import com.gonggugonggu.auth.exception.DuplicateEmailException;
import com.gonggugonggu.auth.exception.DemoLoginUnavailableException;
import com.gonggugonggu.auth.exception.InvalidPasswordException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class AuthExceptionHandler {
    @ExceptionHandler(DemoLoginUnavailableException.class)
    ResponseEntity<ApiError> demoLoginUnavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new ApiError("DEMO_LOGIN_UNAVAILABLE", "체험 계정을 사용할 수 없습니다."));
    }

    @ExceptionHandler(DuplicateEmailException.class)
    ResponseEntity<ApiError> duplicateEmail() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("EMAIL_ALREADY_EXISTS", "이미 가입된 이메일입니다."));
    }

    @ExceptionHandler({InvalidPasswordException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class})
    ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new ApiError("INVALID_REQUEST", "요청 값이 올바르지 않습니다."));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ApiError> invalidCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError("INVALID_CREDENTIALS", "이메일 또는 비밀번호가 올바르지 않습니다."));
    }
}
