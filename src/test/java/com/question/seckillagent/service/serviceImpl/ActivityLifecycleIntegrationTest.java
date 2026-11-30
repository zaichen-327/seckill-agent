package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.domain.activity.ActivityLifecycleStatus;
import com.question.seckillagent.entity.AuditLog;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.mapper.AuditLogMapper;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.service.InventoryService;
import com.question.seckillagent.service.SeckillActivityService;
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
class ActivityLifecycleIntegrationTest {

    @Autowired
    private SeckillActivityService seckillActivityService;

    @Autowired
    private SeckillActivityMapper seckillActivityMapper;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private AuditLogMapper auditLogMapper;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void draftCanBeSubmittedApprovedAndPublished() {
        SeckillActivity activity = new SeckillActivity();
        activity.setName("LIFECYCLE-TEST-" + System.nanoTime());
        activity.setProductId(9998L);
        activity.setOriginalPrice(new BigDecimal("20.00"));
        activity.setSeckillPrice(new BigDecimal("10.00"));
        activity.setInitialStock(5);
        activity.setAvailableStock(5);
        activity.setLifecycleStatus(ActivityLifecycleStatus.DRAFT);
        activity.setStartTime(LocalDateTime.now().plusHours(1));
        activity.setEndTime(LocalDateTime.now().plusHours(2));
        seckillActivityMapper.insert(activity);

        String stockKey = "seckill:stock:" + activity.getId();
        try {
            seckillActivityService.submitForApproval(activity.getId(), 1L);
            seckillActivityService.approve(activity.getId(), 2L);
            seckillActivityService.publish(activity.getId(), 2L);

            SeckillActivity published = seckillActivityMapper.selectById(activity.getId());
            assertEquals(ActivityLifecycleStatus.PUBLISHED, published.getLifecycleStatus());
            assertNotNull(published.getPublishedAt());
            assertEquals("5", stringRedisTemplate.opsForValue().get(stockKey));

            InventoryAccount account = inventoryService.getAccount(activity.getId());
            assertNotNull(account);
            assertEquals(5, account.getTotal());
            assertEquals(5, account.getAvailable());

            Long auditCount = auditLogMapper.selectCount(new QueryWrapper<AuditLog>()
                    .eq("target_type", "ACTIVITY")
                    .eq("target_id", activity.getId()));
            assertEquals(3L, auditCount);
        } finally {
            stringRedisTemplate.delete(stockKey);
        }
    }
}
