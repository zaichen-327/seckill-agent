package com.question.seckillagent.domain.activity;

import com.question.seckillagent.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActivityStateMachineTest {

    @Test
    void draftCanSubmitForApproval() {
        assertTrue(ActivityStateMachine.canTransition(
                ActivityLifecycleStatus.DRAFT, ActivityLifecycleStatus.PENDING_APPROVAL));
        assertDoesNotThrow(() -> ActivityStateMachine.requireTransition(
                ActivityLifecycleStatus.DRAFT, ActivityLifecycleStatus.PENDING_APPROVAL));
    }

    @Test
    void draftCannotPublishDirectly() {
        assertFalse(ActivityStateMachine.canTransition(
                ActivityLifecycleStatus.DRAFT, ActivityLifecycleStatus.PUBLISHED));
        assertThrows(BusinessException.class, () -> ActivityStateMachine.requireTransition(
                ActivityLifecycleStatus.DRAFT, ActivityLifecycleStatus.PUBLISHED));
    }

    @Test
    void pendingApprovalCanBeApproved() {
        assertTrue(ActivityStateMachine.canTransition(
                ActivityLifecycleStatus.PENDING_APPROVAL, ActivityLifecycleStatus.APPROVED));
    }

    @Test
    void publishedCannotGoBackToDraft() {
        assertFalse(ActivityStateMachine.canTransition(
                ActivityLifecycleStatus.PUBLISHED, ActivityLifecycleStatus.DRAFT));
        assertThrows(BusinessException.class, () -> ActivityStateMachine.requireTransition(
                ActivityLifecycleStatus.PUBLISHED, ActivityLifecycleStatus.DRAFT));
    }
}
