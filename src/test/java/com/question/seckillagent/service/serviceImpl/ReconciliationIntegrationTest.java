package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.ReconciliationDiff;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.mapper.InventoryAccountMapper;
import com.question.seckillagent.mapper.ReconciliationDiffMapper;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.service.ReconciliationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@Transactional
class ReconciliationIntegrationTest {

    @Autowired
    private ReconciliationService reconciliationService;

    @Autowired
    private SeckillActivityMapper seckillActivityMapper;

    @Autowired
    private InventoryAccountMapper inventoryAccountMapper;

    @Autowired
    private ReconciliationDiffMapper reconciliationDiffMapper;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void consistentActivityProducesNoDiff() {
        SeckillActivity activity = new SeckillActivity();
        activity.setName("RECON-CONSISTENT-" + System.nanoTime());
        activity.setProductId(9999L);
        activity.setOriginalPrice(new BigDecimal("10.00"));
        activity.setSeckillPrice(new BigDecimal("5.00"));
        activity.setInitialStock(10);
        activity.setAvailableStock(10);
        activity.setStartTime(LocalDateTime.now().minusMinutes(1));
        activity.setEndTime(LocalDateTime.now().plusHours(1));
        seckillActivityMapper.insert(activity);

        InventoryAccount account = new InventoryAccount();
        account.setActivityId(activity.getId());
        account.setTotal(10);
        account.setAvailable(10);
        account.setReserved(0);
        account.setSold(0);
        inventoryAccountMapper.insert(account);

        String stockKey = "seckill:stock:" + activity.getId();
        stringRedisTemplate.opsForValue().set(stockKey, "10");
        try {
            assertNotNull(reconciliationService.runReconciliation());
            Long diffCount = reconciliationDiffMapper.selectCount(new QueryWrapper<ReconciliationDiff>()
                    .eq("activity_id", activity.getId()));
            assertEquals(0L, diffCount);
        } finally {
            stringRedisTemplate.delete(stockKey);
        }
    }
}
