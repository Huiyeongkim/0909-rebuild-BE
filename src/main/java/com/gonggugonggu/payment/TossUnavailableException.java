package com.gonggugonggu.payment;

public class TossUnavailableException extends RuntimeException {
    public TossUnavailableException() {
        super("Toss 결제 상태를 확인할 수 없습니다.");
    }
}
