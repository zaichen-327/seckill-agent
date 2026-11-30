package com.question.seckillagent.dto.ops;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class BusinessMetricsDTO {

    private LocalDateTime timestamp;

    private OverallMetrics overall;

    private List<ActivityMetrics> activities;

    @Data
    public static class OverallMetrics {
        private Long totalActivities;
        private Long createdOrders;
        private Long pendingOrders;
        private Long paidOrders;
        private Long cancelledOrders;
        private Long refundedOrders;
        private Long totalStock;
        private Long availableStock;
        private Long reservedStock;
        private Long soldStock;
        private BigDecimal gmv;
        private BigDecimal paymentRate;
        private BigDecimal sellThroughRate;
        private BigDecimal cancelRate;
        private BigDecimal refundRate;
        private Long openDiffCount;
    }

    @Data
    public static class ActivityMetrics {
        private Long activityId;
        private String name;
        private String lifecycleStatus;
        private Long totalStock;
        private Long availableStock;
        private Long reservedStock;
        private Long soldStock;
        private Long createdOrders;
        private Long pendingOrders;
        private Long paidOrders;
        private Long cancelledOrders;
        private Long refundedOrders;
        private BigDecimal gmv;
        private BigDecimal paymentRate;
        private BigDecimal sellThroughRate;
        private BigDecimal cancelRate;
        private BigDecimal refundRate;
        private Long openDiffCount;
    }
}
