package com.question.seckillagent.controller;

import com.question.seckillagent.common.Result;
import com.question.seckillagent.context.UserContext;
import com.question.seckillagent.dto.PaymentCallbackRequest;
import com.question.seckillagent.service.PaymentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/payment")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/{orderId}/create")
    public Result<String> create(@PathVariable Long orderId) {
        Long userId = UserContext.getUserId();
        log.info("创建 mock 支付单，orderId={}，userId={}", orderId, userId);
        return Result.success(paymentService.createPayment(orderId, userId));
    }

    @PostMapping("/callback")
    public Result<Void> callback(@RequestBody PaymentCallbackRequest request) {
        log.info("收到 mock 支付回调，paymentNo={}，success={}", request.getPaymentNo(), request.isSuccess());
        paymentService.handleCallback(request.getPaymentNo(), request.isSuccess());
        return Result.success();
    }
}
