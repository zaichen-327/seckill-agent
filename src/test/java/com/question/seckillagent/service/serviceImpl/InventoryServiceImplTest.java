package com.question.seckillagent.service.serviceImpl;

import com.question.seckillagent.domain.inventory.InventoryEventType;
import com.question.seckillagent.entity.InventoryLedger;
import com.question.seckillagent.exception.BusinessException;
import com.question.seckillagent.mapper.InventoryAccountMapper;
import com.question.seckillagent.mapper.InventoryLedgerMapper;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InventoryServiceImplTest {

    private final InventoryAccountMapper accountMapper = mock(InventoryAccountMapper.class);
    private final InventoryLedgerMapper ledgerMapper = mock(InventoryLedgerMapper.class);
    private final SeckillActivityMapper activityMapper = mock(SeckillActivityMapper.class);
    private final InventoryServiceImpl inventoryService =
            new InventoryServiceImpl(accountMapper, ledgerMapper, activityMapper);

    @Test
    void reserveIsIdempotentWhenLedgerAlreadyExists() {
        when(ledgerMapper.selectCount(any())).thenReturn(1L);

        assertFalse(inventoryService.reserve(1L, 100L));
        verify(accountMapper, never()).update(any(), any());
    }

    @Test
    void reserveWritesLedgerAfterAccountUpdate() {
        when(ledgerMapper.selectCount(any())).thenReturn(0L);
        when(accountMapper.update(any(), any())).thenReturn(1);

        assertTrue(inventoryService.reserve(1L, 100L));

        ArgumentCaptor<InventoryLedger> captor = ArgumentCaptor.forClass(InventoryLedger.class);
        verify(ledgerMapper).insert(captor.capture());
        assertEquals(InventoryEventType.RESERVE, captor.getValue().getType());
        assertEquals("ORDER_RESERVE:100", captor.getValue().getIdempotencyKey());
    }

    @Test
    void reserveFailsWhenNoAvailableStock() {
        when(ledgerMapper.selectCount(any())).thenReturn(0L);
        when(accountMapper.update(any(), any())).thenReturn(0);

        assertThrows(BusinessException.class, () -> inventoryService.reserve(1L, 100L));
        verify(ledgerMapper, never()).insert(any());
    }
}
