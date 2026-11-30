package com.question.seckillagent.service.serviceImpl;

import com.question.seckillagent.domain.activity.ActivityLifecycleStatus;
import com.question.seckillagent.dto.ops.BusinessMetricsDTO;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.SeckillActivity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BusinessMetricsServiceTest {

    @Test
    void calculatesActivityAndOverallMetrics() {
        var activityMapper = mock(com.question.seckillagent.mapper.SeckillActivityMapper.class);
        var orderMapper = mock(com.question.seckillagent.mapper.SeckillOrderMapper.class);
        var accountMapper = mock(com.question.seckillagent.mapper.InventoryAccountMapper.class);
        var diffMapper = mock(com.question.seckillagent.mapper.ReconciliationDiffMapper.class);

        SeckillActivity activity = new SeckillActivity();
        activity.setId(1L);
        activity.setName("测试活动");
        activity.setLifecycleStatus(ActivityLifecycleStatus.PUBLISHED);
        activity.setSeckillPrice(new BigDecimal("10.00"));
        activity.setInitialStock(10);
        activity.setAvailableStock(5);
        when(activityMapper.selectList(null)).thenReturn(List.of(activity));

        InventoryAccount account = new InventoryAccount();
        account.setActivityId(1L);
        account.setTotal(10);
        account.setAvailable(5);
        account.setReserved(1);
        account.setSold(4);
        when(accountMapper.selectList(null)).thenReturn(List.of(account));

        when(orderMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("activity_id", 1L, "status", "PENDING_PAYMENT", "cnt", 2L),
                Map.of("activity_id", 1L, "status", "PAID", "cnt", 3L),
                Map.of("activity_id", 1L, "status", "COMPLETED", "cnt", 1L),
                Map.of("activity_id", 1L, "status", "CANCELLED", "cnt", 1L)
        ));
        when(diffMapper.selectMaps(any())).thenReturn(List.of(
                Map.of("activity_id", 1L, "cnt", 1L)
        ));

        BusinessMetricsDTO dto = new BusinessMetricsServiceImpl(
                activityMapper, orderMapper, accountMapper, diffMapper).getBusinessMetrics();

        assertEquals(7L, dto.getOverall().getCreatedOrders());
        assertEquals(4L, dto.getOverall().getPaidOrders());
        assertEquals(new BigDecimal("40.00"), dto.getOverall().getGmv());
        assertEquals(new BigDecimal("0.5714"), dto.getOverall().getPaymentRate());
        assertEquals(new BigDecimal("0.4000"), dto.getOverall().getSellThroughRate());
        assertEquals(new BigDecimal("0.1429"), dto.getOverall().getCancelRate());
        assertEquals(1L, dto.getOverall().getOpenDiffCount());
        assertEquals(1, dto.getActivities().size());
    }
}
