package com.orderanalytics.analytics.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

public class AnalyticsResponse {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyRevenue {
        private LocalDate date;
        private BigDecimal revenue;
        private Long orderCount;
        private BigDecimal averageOrderValue;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderStatusDistribution {
        private String status;
        private Long count;
        private Double percentage;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TopCustomer {
        private String customerId;
        private String customerName;
        private BigDecimal totalRevenue;
        private Long orderCount;
        private BigDecimal averageOrderValue;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RevenueByCountry {
        private String country;
        private BigDecimal revenue;
        private Long orderCount;
        private Double percentage;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RealTimeMetrics {
        private Long ordersToday;
        private BigDecimal revenueToday;
        private Long ordersThisHour;
        private BigDecimal revenueThisHour;
        private Long pendingOrders;
        private Long processingOrders;
        private Double averageProcessingTime;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CohortAnalysis {
        private String cohortMonth;
        private Map<Integer, Double> retentionRates;
        private Long cohortSize;
        private BigDecimal lifetimeValue;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DataQualityMetrics {
        private LocalDate date;
        private Long totalRecords;
        private Long validRecords;
        private Long invalidRecords;
        private Double qualityScore;
        private Map<String, Long> issuesByType;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DbtTestResult {
        private String testName;
        private String status;
        private String model;
        private String errorMessage;
        private String executedAt;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DataFreshness {
        private String tableName;
        private String lastUpdated;
        private Long recordCount;
        private String freshnessStatus;
        private Integer lagMinutes;
    }
}
