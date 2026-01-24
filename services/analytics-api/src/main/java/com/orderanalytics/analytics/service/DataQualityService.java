package com.orderanalytics.analytics.service;

import com.google.cloud.bigquery.*;
import com.orderanalytics.analytics.dto.AnalyticsResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class DataQualityService {

    private final BigQuery bigQuery;

    @Value("${bigquery.dataset}")
    private String dataset;

    public DataQualityService(@org.springframework.beans.factory.annotation.Autowired(required = false) BigQuery bigQuery) {
        this.bigQuery = bigQuery;
        if (bigQuery == null) {
            log.warn("BigQuery is not configured. Data quality service will return mock data.");
        }
    }

    public Mono<AnalyticsResponse.DataQualityMetrics> getDataQualityMetrics(LocalDate date) {
        // Return mock data if BigQuery is not configured
        if (bigQuery == null) {
            log.info("Returning mock data quality metrics");
            Map<String, Long> issuesByType = new HashMap<>();
            issuesByType.put("missing_order_id", 2L);
            issuesByType.put("missing_customer_id", 3L);
            issuesByType.put("invalid_amount", 1L);
            
            return Mono.just(AnalyticsResponse.DataQualityMetrics.builder()
                .date(date)
                .totalRecords(100L)
                .validRecords(94L)
                .invalidRecords(6L)
                .qualityScore(94.0)
                .issuesByType(issuesByType)
                .build());
        }
        
        String query = String.format("""
            WITH quality_checks AS (
                SELECT
                    COUNT(*) as total_records,
                    COUNTIF(order_id IS NOT NULL AND customer_id IS NOT NULL AND total_amount > 0) as valid_records,
                    COUNTIF(order_id IS NULL) as missing_order_id,
                    COUNTIF(customer_id IS NULL) as missing_customer_id,
                    COUNTIF(total_amount <= 0) as invalid_amount
                FROM `%s.orders_fact`
                WHERE DATE(order_timestamp) = @date
            )
            SELECT
                total_records,
                valid_records,
                (total_records - valid_records) as invalid_records,
                ROUND((valid_records * 100.0 / NULLIF(total_records, 0)), 2) as quality_score,
                missing_order_id,
                missing_customer_id,
                invalid_amount
            FROM quality_checks
            """, dataset);

        QueryJobConfiguration config = QueryJobConfiguration.newBuilder(query)
            .addNamedParameter("date", QueryParameterValue.date(date.toString()))
            .build();

        return executeQuery(config)
            .next()
            .map(row -> {
                Map<String, Long> issuesByType = new HashMap<>();
                issuesByType.put("missing_order_id", row.get("missing_order_id").getLongValue());
                issuesByType.put("missing_customer_id", row.get("missing_customer_id").getLongValue());
                issuesByType.put("invalid_amount", row.get("invalid_amount").getLongValue());

                return AnalyticsResponse.DataQualityMetrics.builder()
                    .date(date)
                    .totalRecords(row.get("total_records").getLongValue())
                    .validRecords(row.get("valid_records").getLongValue())
                    .invalidRecords(row.get("invalid_records").getLongValue())
                    .qualityScore(row.get("quality_score").getDoubleValue())
                    .issuesByType(issuesByType)
                    .build();
            })
            .defaultIfEmpty(AnalyticsResponse.DataQualityMetrics.builder()
                .date(date)
                .totalRecords(0L)
                .validRecords(0L)
                .invalidRecords(0L)
                .qualityScore(100.0)
                .issuesByType(new HashMap<>())
                .build());
    }

    public Flux<AnalyticsResponse.DbtTestResult> getDbtTestResults() {
        // This would query dbt test results table if available
        // For now, return mock data
        return Flux.just(
            AnalyticsResponse.DbtTestResult.builder()
                .testName("not_null_orders_order_id")
                .status("passed")
                .model("orders_fact")
                .executedAt(java.time.Instant.now().toString())
                .build(),
            AnalyticsResponse.DbtTestResult.builder()
                .testName("unique_orders_order_id")
                .status("passed")
                .model("orders_fact")
                .executedAt(java.time.Instant.now().toString())
                .build(),
            AnalyticsResponse.DbtTestResult.builder()
                .testName("positive_orders_total_amount")
                .status("passed")
                .model("orders_fact")
                .executedAt(java.time.Instant.now().toString())
                .build()
        );
    }

    public Flux<AnalyticsResponse.DataFreshness> getDataFreshness() {
        String query = String.format("""
            SELECT
                table_name,
                TIMESTAMP_DIFF(CURRENT_TIMESTAMP(), MAX(order_timestamp), MINUTE) as lag_minutes,
                COUNT(*) as record_count,
                MAX(order_timestamp) as last_updated
            FROM `%s.orders_fact`
            CROSS JOIN UNNEST(['orders_fact']) as table_name
            GROUP BY table_name
            """, dataset);

        QueryJobConfiguration config = QueryJobConfiguration.newBuilder(query).build();

        return executeQuery(config)
            .map(row -> {
                int lagMinutes = (int) row.get("lag_minutes").getLongValue();
                String freshnessStatus = lagMinutes < 5 ? "fresh" : lagMinutes < 30 ? "warning" : "stale";

                return AnalyticsResponse.DataFreshness.builder()
                    .tableName(row.get("table_name").getStringValue())
                    .lastUpdated(row.get("last_updated").getStringValue())
                    .recordCount(row.get("record_count").getLongValue())
                    .freshnessStatus(freshnessStatus)
                    .lagMinutes(lagMinutes)
                    .build();
            });
    }

    private Flux<FieldValueList> executeQuery(QueryJobConfiguration config) {
        return Mono.fromCallable(() -> {
                JobId jobId = JobId.newBuilder().setRandomJob().build();
                Job job = bigQuery.create(JobInfo.newBuilder(config).setJobId(jobId).build());
                
                job = job.waitFor();
                if (job == null) {
                    throw new RuntimeException("Job no longer exists");
                }
                if (job.getStatus().getError() != null) {
                    throw new RuntimeException(job.getStatus().getError().toString());
                }
                
                return job.getQueryResults();
            })
            .subscribeOn(Schedulers.boundedElastic())
            .flatMapMany(result -> Flux.fromIterable(result.iterateAll()));
    }
}
