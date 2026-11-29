package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.domain.order.OrderStatus;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.mapper.SeckillOrderMapper;
import com.question.seckillagent.service.OrderService;
import com.question.seckillagent.service.OrderTimeoutService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class OrderTimeoutServiceImpl implements OrderTimeoutService {

    private static final int BATCH_SIZE = 100;

    private final SeckillOrderMapper seckillOrderMapper;
    private final OrderService orderService;

    public OrderTimeoutServiceImpl(SeckillOrderMapper seckillOrderMapper, OrderService orderService) {
        this.seckillOrderMapper = seckillOrderMapper;
        this.orderService = orderService;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void scheduledCancelExpiredOrders() {
        int count = cancelExpiredOrders();
        if (count > 0) {
            log.info("超时订单取消完成，count={}", count);
        }
    }

    @Override
    public int cancelExpiredOrders() {
        List<SeckillOrder> expiredOrders = seckillOrderMapper.selectList(new QueryWrapper<SeckillOrder>()
                .eq("status", OrderStatus.PENDING_PAYMENT.name())
                .le("expire_at", LocalDateTime.now())
                .orderByAsc("expire_at")
                .last("LIMIT " + BATCH_SIZE));

        int cancelled = 0;
        for (SeckillOrder order : expiredOrders) {
            try {
                orderService.cancelOrder(order.getId(), "TIMEOUT");
                cancelled++;
            } catch (Exception e) {
                log.warn("超时取消失败，orderId={}，原因={}", order.getId(), e.getMessage());
            }
        }
        return cancelled;
    }
}
