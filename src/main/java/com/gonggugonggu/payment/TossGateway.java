package com.gonggugonggu.payment;

import java.util.Optional;

public interface TossGateway {
    TossPayment confirm(String paymentKey, String orderId, long amount, String idempotencyKey);

    Optional<TossPayment> findByOrderId(String orderId);

    TossPayment cancel(String paymentKey, String reason, String idempotencyKey);

    boolean configured();
}
