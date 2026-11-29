package com.question.seckillagent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.question.seckillagent.domain.reconciliation.ReconciliationStatus;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("reconciliation_task")
public class ReconciliationTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String taskNo;

    private ReconciliationStatus status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startedAt;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime finishedAt;

    private Integer totalActivities;

    private Integer diffCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
