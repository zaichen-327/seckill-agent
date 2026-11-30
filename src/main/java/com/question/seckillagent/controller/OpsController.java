package com.question.seckillagent.controller;

import com.question.seckillagent.common.Result;
import com.question.seckillagent.dto.ops.*;
import com.question.seckillagent.dto.ops.BusinessMetricsDTO;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.entity.ReconciliationDiff;
import com.question.seckillagent.entity.ReconciliationTask;
import com.question.seckillagent.service.OpsMetricsService;
import com.question.seckillagent.service.ReconciliationService;
import com.question.seckillagent.service.SeckillActivityService;
import com.question.seckillagent.service.BusinessMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/ops")
@RequiredArgsConstructor
public class OpsController {

    private final OpsMetricsService opsMetricsService;
    private final SeckillActivityService seckillActivityService;
    private final ReconciliationService reconciliationService;
    private final BusinessMetricsService businessMetricsService;

    /**
     * 运维指标总览：Agent 巡检的"眼睛"，一次看清活动 / MQ / Redis 状态
     * Agent 定时拉取：正常不动、死信积压触发排查、库存对不上告警运营
     */
    @GetMapping("/metrics")
    public Result<OpsMetricsDTO> metrics() {
        log.info("Agent 拉取运维指标");
        return Result.success(opsMetricsService.getMetrics());
    }

    @GetMapping("/activities")
    public Result<List<OpsActivityDTO>> listActivities(){
        log.info("查询活动列表");
        return Result.success(opsMetricsService.listActivities());
    }

    @GetMapping("/orders")
    public Result<List<OpsOrderDTO>> listResult(
            @RequestParam(required = false) Long activityId,
            @RequestParam(defaultValue = "20") Integer limit){
        log.info("查询最近订单，activityId = {}。limit = {}", activityId, limit);
        return Result.success(opsMetricsService.listRecentOrders(activityId, limit));
    }

    @PostMapping("/activities/{id}/publish")
    public Result<OpsPublishResultDTO> publishActivity(
            @PathVariable("id") Long activityId,
            @RequestBody(required = false) OpsPublishRequest request){
        log.info("发布活动，activityId={}", activityId);
        return Result.success(opsMetricsService.publishActivity(activityId, request));
    }

    @PostMapping("/activities")
    public Result<Void> createActivity(@RequestBody SeckillActivity activity) {
        log.info("管理员创建秒杀活动，名字={}，商品ID={}", activity.getName(), activity.getProductId());
        seckillActivityService.create(activity);
        return Result.success();
    }

    @PostMapping("/activities/{id}/submit")
    public Result<Void> submitActivity(@PathVariable Long id) {
        seckillActivityService.submitForApproval(id, com.question.seckillagent.context.UserContext.getUserId());
        return Result.success();
    }

    @PostMapping("/activities/{id}/approve")
    public Result<Void> approveActivity(@PathVariable Long id) {
        seckillActivityService.approve(id, com.question.seckillagent.context.UserContext.getUserId());
        return Result.success();
    }

    @PostMapping("/activities/{id}/reject")
    public Result<Void> rejectActivity(@PathVariable Long id,
                                       @RequestParam(required = false) String remark) {
        seckillActivityService.reject(id, com.question.seckillagent.context.UserContext.getUserId(), remark);
        return Result.success();
    }

    @GetMapping("/activities/pending")
    public Result<List<SeckillActivity>> pendingActivities() {
        return Result.success(seckillActivityService.listPendingApproval());
    }

    @PostMapping("/reconciliation/run")
    public Result<ReconciliationTask> runReconciliation() {
        log.info("管理员触发日终对账");
        return Result.success(reconciliationService.runReconciliation());
    }

    @GetMapping("/reconciliation/diffs")
    public Result<List<ReconciliationDiff>> listOpenDiffs() {
        return Result.success(reconciliationService.listOpenDiffs());
    }

    @GetMapping("/business-metrics")
    public Result<BusinessMetricsDTO> businessMetrics() {
        return Result.success(businessMetricsService.getBusinessMetrics());
    }
}
