package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.domain.reconciliation.DiffStatus;
import com.question.seckillagent.domain.reconciliation.DiffType;
import com.question.seckillagent.domain.reconciliation.ReconciliationStatus;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.ReconciliationDiff;
import com.question.seckillagent.entity.ReconciliationTask;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.mapper.InventoryAccountMapper;
import com.question.seckillagent.mapper.ReconciliationDiffMapper;
import com.question.seckillagent.mapper.ReconciliationTaskMapper;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.mapper.SeckillOrderMapper;
import com.question.seckillagent.service.ReconciliationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class ReconciliationServiceImpl implements ReconciliationService {

    private static final String STOCK_KEY_PREFIX = "seckill:stock:";

    private final SeckillActivityMapper seckillActivityMapper;
    private final InventoryAccountMapper inventoryAccountMapper;
    private final SeckillOrderMapper seckillOrderMapper;
    private final ReconciliationTaskMapper reconciliationTaskMapper;
    private final ReconciliationDiffMapper reconciliationDiffMapper;
    private final StringRedisTemplate stringRedisTemplate;

    public ReconciliationServiceImpl(SeckillActivityMapper seckillActivityMapper,
                                     InventoryAccountMapper inventoryAccountMapper,
                                     SeckillOrderMapper seckillOrderMapper,
                                     ReconciliationTaskMapper reconciliationTaskMapper,
                                     ReconciliationDiffMapper reconciliationDiffMapper,
                                     StringRedisTemplate stringRedisTemplate) {
        this.seckillActivityMapper = seckillActivityMapper;
        this.inventoryAccountMapper = inventoryAccountMapper;
        this.seckillOrderMapper = seckillOrderMapper;
        this.reconciliationTaskMapper = reconciliationTaskMapper;
        this.reconciliationDiffMapper = reconciliationDiffMapper;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Scheduled(cron = "0 0 2 * * ?")
    public void scheduledReconciliation() {
        ReconciliationTask task = runReconciliation();
        log.info("日终对账完成，taskNo={}，diffCount={}", task.getTaskNo(), task.getDiffCount());
    }

    @Override
    @Transactional
    public ReconciliationTask runReconciliation() {
        ReconciliationTask task = new ReconciliationTask();
        task.setTaskNo("RECON-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + "-" + UUID.randomUUID().toString().substring(0, 8));
        task.setStatus(ReconciliationStatus.RUNNING);
        task.setStartedAt(LocalDateTime.now());
        task.setTotalActivities(0);
        task.setDiffCount(0);
        reconciliationTaskMapper.insert(task);

        List<SeckillActivity> activities = seckillActivityMapper.selectList(null);
        task.setTotalActivities(activities.size());
        Map<Long, Map<String, Long>> orderCounts = loadOrderCounts();
        List<ReconciliationDiff> diffs = new ArrayList<>();

        for (SeckillActivity activity : activities) {
            InventoryAccount account = inventoryAccountMapper.selectOne(new QueryWrapper<InventoryAccount>()
                    .eq("activity_id", activity.getId()));
            if (account == null) {
                addDiff(diffs, task.getId(), activity.getId(), DiffType.ACCOUNT_MISSING,
                        "account present", "null", "库存账户不存在");
                continue;
            }

            int expectedTotal = activity.getInitialStock() == null ? 0 : activity.getInitialStock();
            int actualTotal = account.getTotal() == null ? 0 : account.getTotal();
            int available = account.getAvailable() == null ? 0 : account.getAvailable();
            int reserved = account.getReserved() == null ? 0 : account.getReserved();
            int sold = account.getSold() == null ? 0 : account.getSold();

            if (available + reserved + sold != actualTotal) {
                addDiff(diffs, task.getId(), activity.getId(), DiffType.ACCOUNT_INVARIANT,
                        actualTotal, available + reserved + sold, "available + reserved + sold != total");
            }
            if (actualTotal != expectedTotal) {
                addDiff(diffs, task.getId(), activity.getId(), DiffType.TOTAL_MISMATCH,
                        expectedTotal, actualTotal, "账户 total 与活动 initial_stock 不一致");
            }
            int activityAvailable = activity.getAvailableStock() == null ? 0 : activity.getAvailableStock();
            if (available != activityAvailable) {
                addDiff(diffs, task.getId(), activity.getId(), DiffType.ACTIVITY_STOCK_MISMATCH,
                        activityAvailable, available, "账户 available 与活动 available_stock 不一致");
            }

            checkRedisStock(diffs, task.getId(), activity.getId(), available);

            Map<String, Long> activityOrderCounts = orderCounts.getOrDefault(activity.getId(), Collections.emptyMap());
            long pendingOrders = activityOrderCounts.getOrDefault("PENDING_PAYMENT", 0L);
            long confirmedOrders = activityOrderCounts.getOrDefault("PAID", 0L)
                    + activityOrderCounts.getOrDefault("COMPLETED", 0L);
            if (reserved != pendingOrders) {
                addDiff(diffs, task.getId(), activity.getId(), DiffType.RESERVED_ORDER_MISMATCH,
                        pendingOrders, reserved, "reserved 与待支付订单数不一致");
            }
            if (sold != confirmedOrders) {
                addDiff(diffs, task.getId(), activity.getId(), DiffType.SOLD_ORDER_MISMATCH,
                        confirmedOrders, sold, "sold 与已支付/已完成订单数不一致");
            }
        }

        task.setStatus(diffs.isEmpty() ? ReconciliationStatus.SUCCESS : ReconciliationStatus.DIFF);
        task.setDiffCount(diffs.size());
        task.setFinishedAt(LocalDateTime.now());
        reconciliationTaskMapper.updateById(task);
        return task;
    }

    @Override
    public List<ReconciliationDiff> listOpenDiffs() {
        return reconciliationDiffMapper.selectList(new QueryWrapper<ReconciliationDiff>()
                .eq("status", DiffStatus.OPEN.name())
                .orderByDesc("create_time"));
    }

    private Map<Long, Map<String, Long>> loadOrderCounts() {
        List<Map<String, Object>> rows = seckillOrderMapper.selectMaps(new QueryWrapper<SeckillOrder>()
                .select("activity_id", "status", "COUNT(*) AS cnt")
                .groupBy("activity_id", "status"));
        Map<Long, Map<String, Long>> counts = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Long activityId = ((Number) row.get("activity_id")).longValue();
            counts.computeIfAbsent(activityId, key -> new HashMap<>())
                    .put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return counts;
    }

    private void checkRedisStock(List<ReconciliationDiff> diffs, Long taskId, Long activityId, int accountAvailable) {
        String key = STOCK_KEY_PREFIX + activityId;
        try {
            String redisStock = stringRedisTemplate.opsForValue().get(key);
            if (redisStock == null) {
                addDiff(diffs, taskId, activityId, DiffType.REDIS_KEY_MISSING,
                        accountAvailable, "null", "Redis 库存 key 不存在");
                return;
            }
            int actual = Integer.parseInt(redisStock);
            if (actual != accountAvailable) {
                addDiff(diffs, taskId, activityId, DiffType.REDIS_DB_MISMATCH,
                        accountAvailable, actual, "Redis stock 与账户 available 不一致");
            }
        } catch (Exception e) {
            addDiff(diffs, taskId, activityId, DiffType.REDIS_UNAVAILABLE,
                    accountAvailable, "error", "读取 Redis 失败：" + e.getMessage());
        }
    }

    private void addDiff(List<ReconciliationDiff> diffs, Long taskId, Long activityId,
                         DiffType type, Object expected, Object actual, String detail) {
        ReconciliationDiff diff = new ReconciliationDiff();
        diff.setTaskId(taskId);
        diff.setActivityId(activityId);
        diff.setDiffType(type);
        diff.setExpectedValue(String.valueOf(expected));
        diff.setActualValue(String.valueOf(actual));
        diff.setDetail(detail);
        diff.setStatus(DiffStatus.OPEN);
        reconciliationDiffMapper.insert(diff);
        diffs.add(diff);
    }
}
