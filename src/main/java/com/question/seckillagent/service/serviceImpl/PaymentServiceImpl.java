package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.question.seckillagent.domain.payment.PaymentStatus;
import com.question.seckillagent.entity.PaymentRecord;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.exception.BusinessException;
import com.question.seckillagent.mapper.PaymentRecordMapper;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.mapper.SeckillOrderMapper;
import com.question.seckillagent.service.OrderService;
import com.question.seckillagent.service.PaymentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRecordMapper paymentRecordMapper;
    private final SeckillOrderMapper seckillOrderMapper;
    private final SeckillActivityMapper seckillActivityMapper;
    private final OrderService orderService;

    public PaymentServiceImpl(PaymentRecordMapper paymentRecordMapper,
                              SeckillOrderMapper seckillOrderMapper,
                              SeckillActivityMapper seckillActivityMapper,
                              OrderService orderService) {
        this.paymentRecordMapper = paymentRecordMapper;
        this.seckillOrderMapper = seckillOrderMapper;
        this.seckillActivityMapper = seckillActivityMapper;
        this.orderService = orderService;
    }

    @Override
    @Transactional
    public String createPayment(Long orderId, Long userId) {
        SeckillOrder order = seckillOrderMapper.selectById(orderId);
        if (order == null || !userId.equals(order.getUserId())) {
            throw new BusinessException("订单不存在或无权支付");
        }
        if (order.getStatus() != com.question.seckillagent.domain.order.OrderStatus.PENDING_PAYMENT) {
            throw new BusinessException("当前订单状态不允许支付");
        }

        PaymentRecord existing = paymentRecordMapper.selectOne(new QueryWrapper<PaymentRecord>()
                .eq("order_id", orderId));
        if (existing != null) {
            if (existing.getStatus() == PaymentStatus.PENDING || existing.getStatus() == PaymentStatus.SUCCESS) {
                return existing.getPaymentNo();
            }
            String paymentNo = UUID.randomUUID().toString().replace("-", "");
            paymentRecordMapper.update(null, new UpdateWrapper<PaymentRecord>()
                    .eq("id", existing.getId())
                    .set("payment_no", paymentNo)
                    .set("status", PaymentStatus.PENDING.name())
                    .set("callback_time", null));
            return paymentNo;
        }

        SeckillActivity activity = seckillActivityMapper.selectById(order.getActivityId());
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        PaymentRecord payment = new PaymentRecord();
        payment.setPaymentNo(UUID.randomUUID().toString().replace("-", ""));
        payment.setOrderId(orderId);
        payment.setAmount(activity.getSeckillPrice());
        payment.setStatus(PaymentStatus.PENDING);
        paymentRecordMapper.insert(payment);
        return payment.getPaymentNo();
    }

    @Override
    @Transactional
    public void handleCallback(String paymentNo, boolean success) {
        PaymentRecord payment = paymentRecordMapper.selectOne(new QueryWrapper<PaymentRecord>()
                .eq("payment_no", paymentNo));
        if (payment == null) {
            throw new BusinessException("支付单不存在");
        }
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            return;
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new BusinessException("支付单状态不允许回调");
        }

        if (!success) {
            paymentRecordMapper.update(null, new UpdateWrapper<PaymentRecord>()
                    .eq("id", payment.getId())
                    .eq("status", PaymentStatus.PENDING.name())
                    .set("status", PaymentStatus.FAILED.name())
                    .set("callback_time", LocalDateTime.now()));
            return;
        }

        int updated = paymentRecordMapper.update(null, new UpdateWrapper<PaymentRecord>()
                .eq("id", payment.getId())
                .eq("status", PaymentStatus.PENDING.name())
                .set("status", PaymentStatus.SUCCESS.name())
                .set("callback_time", LocalDateTime.now()));
        if (updated == 0) {
            PaymentRecord latest = paymentRecordMapper.selectById(payment.getId());
            if (latest != null && latest.getStatus() == PaymentStatus.SUCCESS) {
                return;
            }
            throw new BusinessException("支付回调重复或状态已变化");
        }

        orderService.markPaid(payment.getOrderId());
    }
}
