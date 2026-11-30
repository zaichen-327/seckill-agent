package com.question.seckillagent.service;

import com.question.seckillagent.entity.SeckillActivity;

import java.util.List;

public interface SeckillActivityService {
    List<SeckillActivity> list();

    SeckillActivity getById(Long id);

    void create(SeckillActivity activity);

    void submitForApproval(Long id, Long actorId);

    void approve(Long id, Long actorId);

    void reject(Long id, Long actorId, String remark);

    void publish(Long id, Long actorId);

    List<SeckillActivity> listPendingApproval();
}
