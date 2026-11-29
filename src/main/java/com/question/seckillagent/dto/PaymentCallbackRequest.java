package com.question.seckillagent.dto;

import lombok.Data;

@Data
public class PaymentCallbackRequest {

    private String paymentNo;

    private boolean success;
}
