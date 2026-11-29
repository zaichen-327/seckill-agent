package com.question.seckillagent.service;

import com.question.seckillagent.entity.ReconciliationDiff;
import com.question.seckillagent.entity.ReconciliationTask;

import java.util.List;

public interface ReconciliationService {

    ReconciliationTask runReconciliation();

    List<ReconciliationDiff> listOpenDiffs();
}
