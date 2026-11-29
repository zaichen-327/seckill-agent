package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.domain.order.OrderStatus;
import com.question.seckillagent.entity.AuditLog;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.InventoryLedger;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.mapper.AuditLogMapper;
import com.question.seckillagent.mapper.InventoryLedgerMapper;
import com.question.seckillagent.service.InventoryService;
import com.question.seckillagent.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Transactional
class OrderCreationIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private InventoryLedgerMapper inventoryLedgerMapper;

    @Autowired
    private AuditLogMapper auditLogMapper;

    @Test
    void createPendingOrderWritesOrderInventoryAndAudit() {
        long userId = System.nanoTime();
        InventoryAccount before = inventoryService.getAccount(1L);

        SeckillOrder order = orderService.createPendingOrder(1L, userId, UUID.randomUUID().toString());

        assertEquals(OrderStatus.PENDING_PAYMENT, order.getStatus());
        InventoryAccount after = inventoryService.getAccount(1L);
        assertEquals(before.getAvailable() - 1, after.getAvailable());
        assertEquals(before.getReserved() + 1, after.getReserved());

        Long ledgerCount = inventoryLedgerMapper.selectCount(new QueryWrapper<InventoryLedger>()
                .eq("idempotency_key", "ORDER_RESERVE:" + order.getId()));
        assertEquals(1L, ledgerCount);

        Long orderAuditCount = auditLogMapper.selectCount(new QueryWrapper<AuditLog>()
                .eq("target_type", "ORDER")
                .eq("target_id", order.getId()));
        assertEquals(1L, orderAuditCount);
    }
}
