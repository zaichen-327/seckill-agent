package com.question.seckillagent.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.question.seckillagent.domain.inventory.InventoryEventType;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inventory_ledger")
public class InventoryLedger {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long activityId;

    private Long orderId;

    private InventoryEventType type;

    private Integer quantity;

    private String idempotencyKey;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
