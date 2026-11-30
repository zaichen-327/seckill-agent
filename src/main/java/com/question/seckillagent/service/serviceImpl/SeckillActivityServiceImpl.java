package com.question.seckillagent.service.serviceImpl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.question.seckillagent.context.UserContext;
import com.question.seckillagent.domain.activity.ActivityLifecycleStatus;
import com.question.seckillagent.domain.activity.ActivityStateMachine;
import com.question.seckillagent.domain.audit.AuditAction;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.exception.BusinessException;
import com.question.seckillagent.mapper.SeckillActivityMapper;
import com.question.seckillagent.service.AuditService;
import com.question.seckillagent.service.InventoryService;
import com.question.seckillagent.service.SeckillActivityService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class SeckillActivityServiceImpl implements SeckillActivityService {
    private final SeckillActivityMapper seckillActivityMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    public SeckillActivityServiceImpl(SeckillActivityMapper seckillActivityMapper,
                                      StringRedisTemplate stringRedisTemplate,
                                      InventoryService inventoryService,
                                      AuditService auditService){
        this.seckillActivityMapper = seckillActivityMapper;
        this.stringRedisTemplate = stringRedisTemplate;
        this.inventoryService = inventoryService;
        this.auditService = auditService;
    }

    @Override
    public List<SeckillActivity> list() {
        return seckillActivityMapper.selectList(null);
    }

    @Override
    public SeckillActivity getById(Long id) {
        //在接口调用成功但是无法返回数据时把信息返回前端，避免活动不存在却返回成功调用的逻辑
        SeckillActivity activity = seckillActivityMapper.selectById(id);
        if(activity == null){
            throw new BusinessException("活动不存在");
        }
        return activity;
    }

    @Override
    public void create(SeckillActivity activity) {
        if (activity.getLifecycleStatus() == null) {
            activity.setLifecycleStatus(ActivityLifecycleStatus.DRAFT);
        }
        seckillActivityMapper.insert(activity);
        // 测试环境都有，因为测试环境需要频繁重启测试新功能，测试活动基本都是发布在同一个id之下，所以要清除redis缓存
        // 生产环境里面一般不会出现这个情况
        stringRedisTemplate.delete("seckill:stock:" + activity.getId());
        auditService.record(UserContext.getUserId(), currentRole(), AuditAction.ACTIVITY_CREATED,
                "ACTIVITY", activity.getId(), null, Map.of("lifecycleStatus", activity.getLifecycleStatus().name()));
    }

    @Override
    @Transactional
    public void submitForApproval(Long id, Long actorId) {
        SeckillActivity activity = seckillActivityMapper.selectById(id);
        if(activity == null){
            throw new BusinessException("活动不存在");
        }
        ActivityStateMachine.requireTransition(activity.getLifecycleStatus(), ActivityLifecycleStatus.PENDING_APPROVAL);
        seckillActivityMapper.update(null, new UpdateWrapper<SeckillActivity>()
                .eq("id", id)
                .set("lifecycle_status", ActivityLifecycleStatus.PENDING_APPROVAL.name()));
        auditService.record(actorId, currentRole(), AuditAction.ACTIVITY_SUBMITTED,
                "ACTIVITY", id, null, Map.of("lifecycleStatus", ActivityLifecycleStatus.PENDING_APPROVAL.name()));
    }

    @Override
    @Transactional
    public void approve(Long id, Long actorId) {
        SeckillActivity activity = seckillActivityMapper.selectById(id);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        ActivityStateMachine.requireTransition(activity.getLifecycleStatus(), ActivityLifecycleStatus.APPROVED);
        seckillActivityMapper.update(null, new UpdateWrapper<SeckillActivity>()
                .eq("id", id)
                .set("lifecycle_status", ActivityLifecycleStatus.APPROVED.name())
                .set("approved_by", actorId));
        auditService.record(actorId, currentRole(), AuditAction.ACTIVITY_APPROVED,
                "ACTIVITY", id, null, Map.of("lifecycleStatus", ActivityLifecycleStatus.APPROVED.name()));
    }

    @Override
    @Transactional
    public void reject(Long id, Long actorId, String remark) {
        SeckillActivity activity = seckillActivityMapper.selectById(id);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        ActivityStateMachine.requireTransition(activity.getLifecycleStatus(), ActivityLifecycleStatus.REJECTED);
        seckillActivityMapper.update(null, new UpdateWrapper<SeckillActivity>()
                .eq("id", id)
                .set("lifecycle_status", ActivityLifecycleStatus.REJECTED.name()));
        auditService.record(actorId, currentRole(), AuditAction.ACTIVITY_REJECTED,
                "ACTIVITY", id, null, Map.of("lifecycleStatus", ActivityLifecycleStatus.REJECTED.name(),
                        "remark", remark == null ? "" : remark));
    }

    @Override
    @Transactional
    public void publish(Long id, Long actorId) {
        SeckillActivity activity = seckillActivityMapper.selectById(id);
        if(activity == null){
            throw new BusinessException("活动不存在");
        }
        if (activity.getLifecycleStatus() != ActivityLifecycleStatus.PUBLISHED) {
            ActivityStateMachine.requireTransition(activity.getLifecycleStatus(), ActivityLifecycleStatus.PUBLISHED);
        }
        inventoryService.initializeAccount(id);
        stringRedisTemplate.opsForValue().set("seckill:stock:" + id, String.valueOf(activity.getAvailableStock()));
        seckillActivityMapper.update(null, new UpdateWrapper<SeckillActivity>()
                .eq("id", id)
                .set("lifecycle_status", ActivityLifecycleStatus.PUBLISHED.name())
                .set("published_at", LocalDateTime.now()));
        auditService.record(actorId, currentRole(), AuditAction.ACTIVITY_PUBLISHED,
                "ACTIVITY", id, null, Map.of("lifecycleStatus", ActivityLifecycleStatus.PUBLISHED.name()));
    }

    @Override
    public List<SeckillActivity> listPendingApproval() {
        return seckillActivityMapper.selectList(new QueryWrapper<SeckillActivity>()
                .eq("lifecycle_status", ActivityLifecycleStatus.PENDING_APPROVAL.name())
                .orderByAsc("create_time"));
    }

    private String currentRole() {
        return UserContext.getRole() == null ? "SYSTEM" : UserContext.getRole();
    }
}
