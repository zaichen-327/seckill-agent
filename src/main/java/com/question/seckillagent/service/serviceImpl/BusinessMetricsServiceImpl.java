package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.domain.reconciliation.DiffStatus;
import com.question.seckillagent.dto.ops.BusinessMetricsDTO;
import com.question.seckillagent.entity.InventoryAccount;
import com.question.seckillagent.entity.ReconciliationDiff;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.mapper.InventoryAccountMapper;
import com.question.seckillagent.mapper.ReconciliationDiffMapper;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.mapper.SeckillOrderMapper;
import com.question.seckillagent.service.BusinessMetricsService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class BusinessMetricsServiceImpl implements BusinessMetricsService {

    private final SeckillActivityMapper seckillActivityMapper;
    private final SeckillOrderMapper seckillOrderMapper;
    private final InventoryAccountMapper inventoryAccountMapper;
    private final ReconciliationDiffMapper reconciliationDiffMapper;

    public BusinessMetricsServiceImpl(SeckillActivityMapper seckillActivityMapper,
                                      SeckillOrderMapper seckillOrderMapper,
                                      InventoryAccountMapper inventoryAccountMapper,
                                      ReconciliationDiffMapper reconciliationDiffMapper) {
        this.seckillActivityMapper = seckillActivityMapper;
        this.seckillOrderMapper = seckillOrderMapper;
        this.inventoryAccountMapper = inventoryAccountMapper;
        this.reconciliationDiffMapper = reconciliationDiffMapper;
    }

    @Override
    public BusinessMetricsDTO getBusinessMetrics() {
        BusinessMetricsDTO dto = new BusinessMetricsDTO();
        dto.setTimestamp(LocalDateTime.now());

        List<SeckillActivity> activities = seckillActivityMapper.selectList(null);
        Map<Long, InventoryAccount> accounts = loadAccounts();
        Map<Long, Map<String, Long>> orderCounts = loadOrderCounts();
        Map<Long, Long> diffCounts = loadOpenDiffCounts();

        List<BusinessMetricsDTO.ActivityMetrics> items = new ArrayList<>();
        long totalCreated = 0, totalPending = 0, totalPaid = 0, totalCancelled = 0, totalRefunded = 0;
        long totalStock = 0, totalAvailable = 0, totalReserved = 0, totalSold = 0, totalDiffs = 0;
        BigDecimal totalGmv = BigDecimal.ZERO;

        for (SeckillActivity activity : activities) {
            InventoryAccount account = accounts.get(activity.getId());
            Map<String, Long> counts = orderCounts.getOrDefault(activity.getId(), new HashMap<>());

            long pending = counts.getOrDefault("PENDING_PAYMENT", 0L);
            long paid = counts.getOrDefault("PAID", 0L) + counts.getOrDefault("COMPLETED", 0L);
            long cancelled = counts.getOrDefault("CANCELLED", 0L);
            long refunded = counts.getOrDefault("REFUNDED", 0L);
            long created = pending + paid + cancelled + refunded;
            long stock = account == null ? safe(activity.getInitialStock()) : safe(account.getTotal());
            long available = account == null ? safe(activity.getAvailableStock()) : safe(account.getAvailable());
            long reserved = account == null ? 0L : safe(account.getReserved());
            long sold = account == null ? 0L : safe(account.getSold());
            BigDecimal gmv = money(activity.getSeckillPrice(), paid);
            long openDiffs = diffCounts.getOrDefault(activity.getId(), 0L);

            BusinessMetricsDTO.ActivityMetrics item = new BusinessMetricsDTO.ActivityMetrics();
            item.setActivityId(activity.getId());
            item.setName(activity.getName());
            item.setLifecycleStatus(activity.getLifecycleStatus() == null ? null : activity.getLifecycleStatus().name());
            item.setTotalStock(stock);
            item.setAvailableStock(available);
            item.setReservedStock(reserved);
            item.setSoldStock(sold);
            item.setCreatedOrders(created);
            item.setPendingOrders(pending);
            item.setPaidOrders(paid);
            item.setCancelledOrders(cancelled);
            item.setRefundedOrders(refunded);
            item.setGmv(gmv);
            item.setPaymentRate(rate(paid, created));
            item.setSellThroughRate(rate(sold, stock));
            item.setCancelRate(rate(cancelled, created));
            item.setRefundRate(rate(refunded, paid + refunded));
            item.setOpenDiffCount(openDiffs);
            items.add(item);

            totalCreated += created;
            totalPending += pending;
            totalPaid += paid;
            totalCancelled += cancelled;
            totalRefunded += refunded;
            totalStock += stock;
            totalAvailable += available;
            totalReserved += reserved;
            totalSold += sold;
            totalDiffs += openDiffs;
            totalGmv = totalGmv.add(gmv);
        }

        BusinessMetricsDTO.OverallMetrics overall = new BusinessMetricsDTO.OverallMetrics();
        overall.setTotalActivities((long) activities.size());
        overall.setCreatedOrders(totalCreated);
        overall.setPendingOrders(totalPending);
        overall.setPaidOrders(totalPaid);
        overall.setCancelledOrders(totalCancelled);
        overall.setRefundedOrders(totalRefunded);
        overall.setTotalStock(totalStock);
        overall.setAvailableStock(totalAvailable);
        overall.setReservedStock(totalReserved);
        overall.setSoldStock(totalSold);
        overall.setGmv(totalGmv.setScale(2, RoundingMode.HALF_UP));
        overall.setPaymentRate(rate(totalPaid, totalCreated));
        overall.setSellThroughRate(rate(totalSold, totalStock));
        overall.setCancelRate(rate(totalCancelled, totalCreated));
        overall.setRefundRate(rate(totalRefunded, totalPaid + totalRefunded));
        overall.setOpenDiffCount(totalDiffs);

        dto.setOverall(overall);
        dto.setActivities(items);
        return dto;
    }

    private Map<Long, InventoryAccount> loadAccounts() {
        Map<Long, InventoryAccount> map = new HashMap<>();
        for (InventoryAccount account : inventoryAccountMapper.selectList(null)) {
            map.put(account.getActivityId(), account);
        }
        return map;
    }

    private Map<Long, Map<String, Long>> loadOrderCounts() {
        List<Map<String, Object>> rows = seckillOrderMapper.selectMaps(new QueryWrapper<SeckillOrder>()
                .select("activity_id", "status", "COUNT(*) AS cnt")
                .groupBy("activity_id", "status"));
        Map<Long, Map<String, Long>> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Long activityId = ((Number) row.get("activity_id")).longValue();
            result.computeIfAbsent(activityId, key -> new HashMap<>())
                    .put(String.valueOf(row.get("status")), ((Number) row.get("cnt")).longValue());
        }
        return result;
    }

    private Map<Long, Long> loadOpenDiffCounts() {
        List<Map<String, Object>> rows = reconciliationDiffMapper.selectMaps(new QueryWrapper<ReconciliationDiff>()
                .select("activity_id", "COUNT(*) AS cnt")
                .eq("status", DiffStatus.OPEN.name())
                .groupBy("activity_id"));
        Map<Long, Long> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            result.put(((Number) row.get("activity_id")).longValue(), ((Number) row.get("cnt")).longValue());
        }
        return result;
    }

    private BigDecimal money(BigDecimal price, long count) {
        if (price == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return price.multiply(BigDecimal.valueOf(count)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal rate(long numerator, long denominator) {
        if (denominator <= 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 4, RoundingMode.HALF_UP);
    }

    private long safe(Integer value) {
        return value == null ? 0L : value.longValue();
    }
}
