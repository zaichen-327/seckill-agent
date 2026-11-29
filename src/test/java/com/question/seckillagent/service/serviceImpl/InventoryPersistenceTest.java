package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.InventoryLedger;
import com.question.seckillagent.mapper.InventoryLedgerMapper;
import com.question.seckillagent.service.InventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class InventoryPersistenceTest {

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private InventoryLedgerMapper inventoryLedgerMapper;

    @Test
    void seededAccountExists() {
        InventoryAccount account = inventoryService.getAccount(3L);
        assertNotNull(account);
        assertEquals(30, account.getTotal());
        assertEquals(0, account.getAvailable());
        assertEquals(30, account.getSold());
    }

    @Test
    void reserveUpdatesAccountAndWritesIdempotentLedger() {
        long orderId = System.nanoTime();
        InventoryAccount before = inventoryService.getAccount(1L);

        assertTrue(inventoryService.reserve(1L, orderId));

        InventoryAccount after = inventoryService.getAccount(1L);
        assertEquals(before.getAvailable() - 1, after.getAvailable());
        assertEquals(before.getReserved() + 1, after.getReserved());

        Long ledgerCount = inventoryLedgerMapper.selectCount(new QueryWrapper<InventoryLedger>()
                .eq("idempotency_key", "ORDER_RESERVE:" + orderId));
        assertEquals(1L, ledgerCount);

        assertFalse(inventoryService.reserve(1L, orderId));
    }
}
