package com.question.seckillagent.controller;

import com.question.seckillagent.common.Result;
import com.question.seckillagent.context.UserContext;
import com.question.seckillagent.entity.SeckillActivity;
import com.question.seckillagent.service.SeckillActivityService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/operator/activities")
@RequiredArgsConstructor
public class OperatorActivityController {

    private final SeckillActivityService seckillActivityService;

    @GetMapping
    public Result<java.util.List<SeckillActivity>> list() {
        return Result.success(seckillActivityService.list());
    }

    @PostMapping
    public Result<Void> create(@RequestBody SeckillActivity activity) {
        log.info("运营创建活动，name={}", activity.getName());
        seckillActivityService.create(activity);
        return Result.success();
    }

    @PostMapping("/{id}/submit")
    public Result<Void> submit(@PathVariable Long id) {
        seckillActivityService.submitForApproval(id, UserContext.getUserId());
        return Result.success();
    }

    @GetMapping("/pending")
    public Result<java.util.List<SeckillActivity>> pending() {
        return Result.success(seckillActivityService.listPendingApproval());
    }
}
