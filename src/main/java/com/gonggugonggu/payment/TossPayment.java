package com.gonggugonggu.payment;

public record TossPayment(String paymentKey, String orderId, long totalAmount, String status) {
}
