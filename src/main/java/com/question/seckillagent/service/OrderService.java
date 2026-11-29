package com.question.seckillagent.service;

import com.question.seckillagent.entity.SeckillOrder;

public interface OrderService {

    SeckillOrder createPendingOrder(Long activityId, Long userId, String messageId);

    SeckillOrder markPaid(Long orderId);

    SeckillOrder cancelOrder(Long orderId, String reason);

    SeckillOrder findOrder(Long activityId, Long userId);
}
