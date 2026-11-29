package com.question.seckillagent.service;

public interface PaymentService {

    String createPayment(Long orderId, Long userId);

    void handleCallback(String paymentNo, boolean success);
}
