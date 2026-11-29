package com.question.seckillagent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.question.seckillagent.domain.reconciliation.DiffStatus;
import com.question.seckillagent.domain.reconciliation.DiffType;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("reconciliation_diff")
public class ReconciliationDiff {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long taskId;

    private Long activityId;

    private DiffType diffType;

    private String expectedValue;

    private String actualValue;

    private String detail;

    private DiffStatus status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
