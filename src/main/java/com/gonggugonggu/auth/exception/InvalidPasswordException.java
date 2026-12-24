package com.gonggugonggu.auth.exception;

public class InvalidPasswordException extends RuntimeException {
    public InvalidPasswordException() {
        super("비밀번호는 UTF-8 기준 72바이트 이하여야 합니다.");
    }
}
