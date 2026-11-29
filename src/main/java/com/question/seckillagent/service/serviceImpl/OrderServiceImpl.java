package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.question.seckillagent.domain.audit.AuditAction;
import com.question.seckillagent.domain.order.OrderStatus;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.exception.BusinessException;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.mapper.SeckillOrderMapper;
import com.question.seckillagent.service.AuditService;
import com.question.seckillagent.service.InventoryService;
import com.question.seckillagent.service.OrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class OrderServiceImpl implements OrderService {

    private final SeckillOrderMapper seckillOrderMapper;
    private final SeckillActivityMapper seckillActivityMapper;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    public OrderServiceImpl(SeckillOrderMapper seckillOrderMapper,
                            SeckillActivityMapper seckillActivityMapper,
                            InventoryService inventoryService,
                            AuditService auditService) {
        this.seckillOrderMapper = seckillOrderMapper;
        this.seckillActivityMapper = seckillActivityMapper;
        this.inventoryService = inventoryService;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public SeckillOrder createPendingOrder(Long activityId, Long userId) {
        if (activityId == null || userId == null) {
            throw new BusinessException("活动和用户不能为空");
        }

        SeckillOrder order = new SeckillOrder();
        order.setActivityId(activityId);
        order.setUserId(userId);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        seckillOrderMapper.insert(order);

        int affected = seckillActivityMapper.update(null, new UpdateWrapper<SeckillActivity>()
                .eq("id", activityId)
                .ge("available_stock", 1)
                .setSql("available_stock = available_stock - 1"));
        if (affected == 0) {
            throw new BusinessException("活动库存不足");
        }

        if (!inventoryService.reserve(activityId, order.getId())) {
            throw new BusinessException("库存预占已存在");
        }

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("activityId", activityId);
        after.put("status", OrderStatus.PENDING_PAYMENT.name());
        auditService.record(userId, "USER", AuditAction.ORDER_CREATED,
                "ORDER", order.getId(), null, after);
        auditService.record(userId, "USER", AuditAction.INVENTORY_RESERVED,
                "INVENTORY", activityId, null,
                Map.of("orderId", order.getId(), "quantity", 1));
        return order;
    }
}
