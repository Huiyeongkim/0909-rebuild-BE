package com.gonggugonggu.operator.exception;

public class OperatorApplicationConflictException extends RuntimeException {
    private final String code;

    public OperatorApplicationConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
