package com.question.seckillagent.domain.activity;

import com.question.seckillagent.exception.BusinessException;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public final class ActivityStateMachine {

    private static final Map<ActivityLifecycleStatus, Set<ActivityLifecycleStatus>> ALLOWED =
            new EnumMap<>(ActivityLifecycleStatus.class);

    static {
        ALLOWED.put(ActivityLifecycleStatus.DRAFT,
                EnumSet.of(ActivityLifecycleStatus.PENDING_APPROVAL, ActivityLifecycleStatus.CANCELLED));
        ALLOWED.put(ActivityLifecycleStatus.PENDING_APPROVAL,
                EnumSet.of(ActivityLifecycleStatus.APPROVED, ActivityLifecycleStatus.REJECTED));
        ALLOWED.put(ActivityLifecycleStatus.REJECTED,
                EnumSet.of(ActivityLifecycleStatus.PENDING_APPROVAL));
        ALLOWED.put(ActivityLifecycleStatus.APPROVED,
                EnumSet.of(ActivityLifecycleStatus.PUBLISHED));
        ALLOWED.put(ActivityLifecycleStatus.PUBLISHED, EnumSet.noneOf(ActivityLifecycleStatus.class));
        ALLOWED.put(ActivityLifecycleStatus.CANCELLED, EnumSet.noneOf(ActivityLifecycleStatus.class));
    }

    private ActivityStateMachine() {
    }

    public static boolean canTransition(ActivityLifecycleStatus from, ActivityLifecycleStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED.getOrDefault(from, Collections.emptySet()).contains(to);
    }

    public static void requireTransition(ActivityLifecycleStatus from, ActivityLifecycleStatus to) {
        if (!canTransition(from, to)) {
            throw new BusinessException("非法活动状态迁移：" + from + " -> " + to);
        }
    }
}
