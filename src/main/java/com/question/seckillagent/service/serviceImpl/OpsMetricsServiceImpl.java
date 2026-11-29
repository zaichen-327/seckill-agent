package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.question.seckillagent.dto.ops.*;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.entity.SeckillOrder;
import com.question.seckillagent.exception.BusinessException;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.mapper.SeckillOrderMapper;
import com.question.seckillagent.service.InventoryService;
import com.question.seckillagent.service.OpsMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
// 找到了一个可以不用写改造函数的注解
@RequiredArgsConstructor
public class OpsMetricsServiceImpl implements OpsMetricsService {

    private static final String STOCK_KEY_PREFIX = "seckill:stock:";
    private static final String ORDER_QUEUE = "seckill.order.queue";
    private static final String ORDER_DLQ = "seckill.order.dlq";

    private final SeckillActivityMapper seckillActivityMapper;
    private final SeckillOrderMapper seckillOrderMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final AmqpAdmin amqpAdmin;
    private final InventoryService inventoryService;

    @Override
    public OpsMetricsDTO getMetrics() {
        OpsMetricsDTO dto = new OpsMetricsDTO();
        dto.setTimestamp(LocalDateTime.now());
        dto.setActivities(buildActivityMetrics());
        dto.setMq(buildMqMetrics());
        dto.setRedis(buildRedisMetrics());
        log.info("组装运维指标完成，活动数={}", dto.getActivities().size());
        return dto;
    }

    @Override
    public List<OpsActivityDTO> listActivities() {
        List<SeckillActivity> activities = seckillActivityMapper.selectList(null);
        List<OpsActivityDTO> result = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (SeckillActivity activity : activities) {
            OpsActivityDTO dto = new OpsActivityDTO();
            dto.setId(activity.getId());
            dto.setName(activity.getName());
            dto.setProductId(activity.getProductId());
            dto.setSeckillPrice(activity.getSeckillPrice());
            dto.setOriginalPrice(activity.getOriginalPrice());
            dto.setInitialStock(activity.getInitialStock());
            dto.setAvailableStock(activity.getAvailableStock());
            dto.setStartTime(activity.getStartTime());
            dto.setEndTime(activity.getEndTime());
            dto.setStatus(getActivityStatus(activity, now));
            result.add(dto);
        }
        log.info("查询活动列表，共 {} 个活动", result.size());
        return result;
    }

    @Override
    public List<OpsOrderDTO> listRecentOrders(Long activityId, Integer limit) {
        if (limit == null || limit <= 0 || limit > 100) {
            limit = 20;
        }
        QueryWrapper<SeckillOrder> wrapper = new QueryWrapper<>();
        if (activityId != null) {
            wrapper.eq("activity_id", activityId);
        }
        wrapper.orderByDesc("create_time");
        wrapper.last("LIMIT " + limit);
        List<SeckillOrder> orders = seckillOrderMapper.selectList(wrapper);
        List<OpsOrderDTO> result = new ArrayList<>();
        for (SeckillOrder order : orders) {
            OpsOrderDTO dto = new OpsOrderDTO();
            dto.setId(order.getId());
            dto.setUserId(order.getUserId());
            dto.setActivityId(order.getActivityId());
            dto.setCreateTime(order.getCreateTime());
            result.add(dto);
        }
        log.info("查询最近订单，共 {} 条", result.size());
        return result;
    }

    @Override
    public OpsPublishResultDTO publishActivity(Long activityId, OpsPublishRequest request) {
        if (request == null || !Boolean.TRUE.equals(request.getConfirm())) {
            log.warn("发布未确认，activityId={}", activityId);
            throw new BusinessException("请先确认发布");
        }
        SeckillActivity activity = seckillActivityMapper.selectById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        String stockKey = "seckill:stock:" + activityId;
        if (stringRedisTemplate.hasKey(stockKey)) {
            log.warn("活动已发布，activityId={}", activityId);
            throw new BusinessException("活动已发布");
        }
        inventoryService.initializeAccount(activityId);
        stringRedisTemplate.opsForValue().set(stockKey, String.valueOf(activity.getAvailableStock()));
        log.info("发布活动成功，activityId={}，库存={}", activityId, activity.getAvailableStock());
        OpsPublishResultDTO result = new OpsPublishResultDTO();
        result.setActivityId(activityId);
        result.setStock(activity.getAvailableStock());
        result.setStatus(getActivityStatus(activity, LocalDateTime.now()));
        return result;
    }

    private String getActivityStatus(SeckillActivity activity, LocalDateTime now) {
        if (now.isBefore(activity.getStartTime())) {
            return "NOT_STARTED";
        } else if (now.isAfter(activity.getEndTime())) {
            return "ENDED";
        } else {
            return "RUNNING";
        }
    }

    private List<OpsMetricsDTO.ActivityMetrics> buildActivityMetrics() {
        List<SeckillActivity> activities = seckillActivityMapper.selectList(null);
        if (activities.isEmpty()) {
            return Collections.emptyList();
        }
        LocalDateTime now = LocalDateTime.now();

        List<Long> ids = new ArrayList<>();
        for (SeckillActivity a : activities) {
            ids.add(a.getId());
        }

        Map<Long, Long> orderCountMap = batchCountOrders(ids); // 1 条 SQL
        Map<Long, Long> stockMap = batchGetStock(ids);         // 1 次 Redis

        List<OpsMetricsDTO.ActivityMetrics> result = new ArrayList<>();
        for (SeckillActivity a : activities) {
            OpsMetricsDTO.ActivityMetrics m = new OpsMetricsDTO.ActivityMetrics();
            m.setActivityId(a.getId());
            m.setName(a.getName());
            m.setStartTime(a.getStartTime());
            m.setEndTime(a.getEndTime());
            m.setStatus(getActivityStatus(a, now));
            m.setRedisStock(stockMap.get(a.getId())); // null = 未预热/读不到
            m.setDbOrderCount(orderCountMap.getOrDefault(a.getId(), 0L));
            result.add(m);
        }
        return result;
    }

    /**
     * 1 条 SQL 批量统计：SELECT activity_id, COUNT(*) AS cnt
     * FROM seckill_order WHERE activity_id IN (...) GROUP BY activity_id
     */
    private Map<Long, Long> batchCountOrders(List<Long> activityIds) {
        List<Map<String, Object>> rows = seckillOrderMapper.selectMaps(new QueryWrapper<SeckillOrder>()
                .select("activity_id", "COUNT(*) AS cnt")
                .in("activity_id", activityIds)
                .groupBy("activity_id"));
        Map<Long, Long> map = new HashMap<>();
        for (Map<String, Object> r : rows) {
            Long activityId = ((Number) r.get("activity_id")).longValue();
            Long cnt = ((Number) r.get("cnt")).longValue();
            map.put(activityId, cnt);
        }
        return map;
    }

    /** 1 次 mget 批量拿库存，返回值与 key 一一对应，缺 key 的位置是 null */
    private Map<Long, Long> batchGetStock(List<Long> activityIds) {
        List<String> keys = new ArrayList<>();
        for (Long id : activityIds){
            keys.add(STOCK_KEY_PREFIX + id);
        }
        try {
            List<String> vals = stringRedisTemplate.opsForValue().multiGet(keys);
            Map<Long, Long> map = new HashMap<>();
            for (int i = 0; i < activityIds.size(); i++) {
                String v = vals.get(i);
                if (v != null) {
                    map.put(activityIds.get(i), Long.parseLong(v));
                }
            }
            return map;
        } catch (Exception e) {
            log.warn("批量读取活动库存失败", e);
            return Collections.emptyMap();
        }
    }

    private OpsMetricsDTO.MqMetrics buildMqMetrics() {
        OpsMetricsDTO.MqMetrics mq = new OpsMetricsDTO.MqMetrics();
        mq.setOrderQueueDepth(queueDepth(ORDER_QUEUE));
        mq.setDlqDepth(queueDepth(ORDER_DLQ));
        return mq;
    }

    private Integer queueDepth(String queueName) {
        try {
            Properties props = amqpAdmin.getQueueProperties(queueName);
            if (props == null) {
                return null;
            }
            return (Integer) props.get("QUEUE_MESSAGE_COUNT");
        } catch (Exception e) {
            log.warn("读取队列积压数失败，queue={}", queueName, e);
            return null;
        }
    }

    private OpsMetricsDTO.RedisMetrics buildRedisMetrics() {
        OpsMetricsDTO.RedisMetrics redis = new OpsMetricsDTO.RedisMetrics();
        try {
            String pong = stringRedisTemplate.getConnectionFactory().getConnection().ping();
            redis.setUp("PONG".equalsIgnoreCase(pong));
        } catch (Exception e) {
            log.warn("Redis 连通性检查失败", e);
            redis.setUp(false);
        }
        return redis;
    }
}