package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.question.seckillagent.domain.order.OrderStatus;
import com.question.seckillagent.entity.AuditLog;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.InventoryLedger;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.mapper.AuditLogMapper;
import com.question.seckillagent.mapper.InventoryLedgerMapper;
import com.question.seckillagent.mapper.SeckillOrderMapper;
import com.question.seckillagent.service.InventoryService;
import com.question.seckillagent.service.OrderService;
import com.question.seckillagent.service.OrderTimeoutService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class OrderTimeoutIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderTimeoutService orderTimeoutService;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private SeckillOrderMapper seckillOrderMapper;

    @Autowired
    private InventoryLedgerMapper inventoryLedgerMapper;

    @Autowired
    private AuditLogMapper auditLogMapper;

    @Test
    void expiredOrderIsCancelledAndInventoryReleased() {
        long userId = System.nanoTime();
        InventoryAccount before = inventoryService.getAccount(1L);
        SeckillOrder order = orderService.createPendingOrder(1L, userId, UUID.randomUUID().toString());

        seckillOrderMapper.update(null, new UpdateWrapper<SeckillOrder>()
                .eq("id", order.getId())
                .set("expire_at", LocalDateTime.now().minusMinutes(1)));

        int cancelled = orderTimeoutService.cancelExpiredOrders();
        assertTrue(cancelled >= 1);

        SeckillOrder latest = seckillOrderMapper.selectById(order.getId());
        assertEquals(OrderStatus.CANCELLED, latest.getStatus());

        InventoryAccount after = inventoryService.getAccount(1L);
        assertEquals(before.getAvailable(), after.getAvailable());
        assertEquals(before.getReserved(), after.getReserved());
        assertEquals(before.getSold(), after.getSold());

        Long releaseCount = inventoryLedgerMapper.selectCount(new QueryWrapper<InventoryLedger>()
                .eq("idempotency_key", "ORDER_RELEASE:" + order.getId()));
        assertEquals(1L, releaseCount);

        Long cancelAuditCount = auditLogMapper.selectCount(new QueryWrapper<AuditLog>()
                .eq("target_type", "ORDER")
                .eq("target_id", order.getId())
                .eq("action", "ORDER_CANCELLED"));
        assertEquals(1L, cancelAuditCount);
    }
}
