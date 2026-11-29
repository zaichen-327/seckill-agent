package com.question.seckillagent.service;

import com.question.seckillagent.entity.InventoryAccount;

public interface InventoryService {

    void initializeAccount(Long activityId);

    boolean reserve(Long activityId, Long orderId);

    boolean confirm(Long activityId, Long orderId);

    boolean release(Long activityId, Long orderId);

    InventoryAccount getAccount(Long activityId);
}
