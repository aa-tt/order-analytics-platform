package com.orderanalytics.analytics.service;

import com.google.cloud.bigquery.*;
import com.orderanalytics.analytics.dto.AnalyticsResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Slf4j
public class BigQueryService {

    private final BigQuery bigQuery;

    @Value("${bigquery.dataset}")
    private String dataset;

    public BigQueryService(@org.springframework.beans.factory.annotation.Autowired(required = false) BigQuery bigQuery) {
        this.bigQuery = bigQuery;
        if (bigQuery == null) {
            log.warn("BigQuery is not configured. Using mock data for analytics.");
        }
    }

    public Flux<AnalyticsResponse.DailyRevenue> getDailyRevenue(LocalDate startDate, LocalDate endDate) {
        // Return mock data if BigQuery is not configured
        if (bigQuery == null) {
            log.info("Returning mock daily revenue data");
            return Flux.just(
                AnalyticsResponse.DailyRevenue.builder()
                    .date(LocalDate.now().minusDays(2))
                    .revenue(new BigDecimal("5200.00"))
                    .orderCount(25L)
                    .averageOrderValue(new BigDecimal("208.00"))
                    .build(),
                AnalyticsResponse.DailyRevenue.builder()
                    .date(LocalDate.now().minusDays(1))
                    .revenue(new BigDecimal("7800.00"))
                    .orderCount(38L)
                    .averageOrderValue(new BigDecimal("205.26"))
                    .build(),
                AnalyticsResponse.DailyRevenue.builder()
                    .date(LocalDate.now())
                    .revenue(new BigDecimal("8500.00"))
                    .orderCount(42L)
                    .averageOrderValue(new BigDecimal("202.38"))
                    .build()
            );
        }
        
        String query = String.format("""
            SELECT
                DATE(order_timestamp) as order_date,
                SUM(total_amount) as revenue,
                COUNT(DISTINCT order_id) as order_count,
                AVG(total_amount) as avg_order_value
            FROM `%s.orders_fact`
            WHERE DATE(order_timestamp) BETWEEN @start_date AND @end_date
            GROUP BY order_date
            ORDER BY order_date DESC
            """, dataset);

        QueryJobConfiguration config = QueryJobConfiguration.newBuilder(query)
            .addNamedParameter("start_date", QueryParameterValue.date(startDate.toString()))
            .addNamedParameter("end_date", QueryParameterValue.date(endDate.toString()))
            .build();

        return executeQuery(config)
            .map(row -> AnalyticsResponse.DailyRevenue.builder()
                .date(LocalDate.parse(row.get("order_date").getStringValue()))
                .revenue(new BigDecimal(row.get("revenue").getDoubleValue()))
                .orderCount(row.get("order_count").getLongValue())
                .averageOrderValue(new BigDecimal(row.get("avg_order_value").getDoubleValue()))
                .build());
    }

    public Flux<AnalyticsResponse.OrderStatusDistribution> getOrderStatusDistribution(LocalDate date) {
        // Return mock data if BigQuery is not configured
        if (bigQuery == null) {
            log.info("Returning mock order status distribution");
            return Flux.just(
                AnalyticsResponse.OrderStatusDistribution.builder()
                    .status("COMPLETED")
                    .count(28L)
                    .percentage(66.67)
                    .build(),
                AnalyticsResponse.OrderStatusDistribution.builder()
                    .status("PROCESSING")
                    .count(10L)
                    .percentage(23.81)
                    .build(),
                AnalyticsResponse.OrderStatusDistribution.builder()
                    .status("PENDING")
                    .count(4L)
                    .percentage(9.52)
                    .build()
            );
        }
        
        String query = String.format("""
            WITH status_counts AS (
                SELECT
                    status,
                    COUNT(*) as count
                FROM `%s.orders_fact`
                WHERE DATE(order_timestamp) = @date
                GROUP BY status
            ),
            total_count AS (
                SELECT SUM(count) as total FROM status_counts
            )
            SELECT
                sc.status,
                sc.count,
                ROUND((sc.count * 100.0 / tc.total), 2) as percentage
            FROM status_counts sc
            CROSS JOIN total_count tc
            ORDER BY sc.count DESC
            """, dataset);

        QueryJobConfiguration config = QueryJobConfiguration.newBuilder(query)
            .addNamedParameter("date", QueryParameterValue.date(date.toString()))
            .build();

        return executeQuery(config)
            .map(row -> AnalyticsResponse.OrderStatusDistribution.builder()
                .status(row.get("status").getStringValue())
                .count(row.get("count").getLongValue())
                .percentage(row.get("percentage").getDoubleValue())
                .build());
    }

    public Flux<AnalyticsResponse.TopCustomer> getTopCustomers(int limit) {
        // Return mock data if BigQuery is not configured
        if (bigQuery == null) {
            log.info("Returning mock top customers");
            return Flux.just(
                AnalyticsResponse.TopCustomer.builder()
                    .customerId("CUST-001")
                    .customerName("John Smith")
                    .totalRevenue(new BigDecimal("15500.00"))
                    .orderCount(12L)
                    .averageOrderValue(new BigDecimal("1291.67"))
                    .build(),
                AnalyticsResponse.TopCustomer.builder()
                    .customerId("CUST-002")
                    .customerName("Jane Doe")
                    .totalRevenue(new BigDecimal("12800.00"))
                    .orderCount(10L)
                    .averageOrderValue(new BigDecimal("1280.00"))
                    .build(),
                AnalyticsResponse.TopCustomer.builder()
                    .customerId("CUST-003")
                    .customerName("Bob Johnson")
                    .totalRevenue(new BigDecimal("9500.00"))
                    .orderCount(8L)
                    .averageOrderValue(new BigDecimal("1187.50"))
                    .build()
            );
        }
        
        String query = String.format("""
            SELECT
                customer_id,
                ANY_VALUE(customer_name) as customer_name,
                SUM(total_amount) as total_revenue,
                COUNT(DISTINCT order_id) as order_count,
                AVG(total_amount) as avg_order_value
            FROM `%s.orders_fact`
            WHERE order_timestamp >= TIMESTAMP_SUB(CURRENT_TIMESTAMP(), INTERVAL 90 DAY)
            GROUP BY customer_id
            ORDER BY total_revenue DESC
            LIMIT @limit
            """, dataset);

        QueryJobConfiguration config = QueryJobConfiguration.newBuilder(query)
            .addNamedParameter("limit", QueryParameterValue.int64(limit))
            .build();

        return executeQuery(config)
            .map(row -> AnalyticsResponse.TopCustomer.builder()
                .customerId(row.get("customer_id").getStringValue())
                .customerName(row.get("customer_name").isNull() ? "Unknown" : row.get("customer_name").getStringValue())
                .totalRevenue(new BigDecimal(row.get("total_revenue").getDoubleValue()))
                .orderCount(row.get("order_count").getLongValue())
                .averageOrderValue(new BigDecimal(row.get("avg_order_value").getDoubleValue()))
                .build());
    }

    public Flux<AnalyticsResponse.RevenueByCountry> getRevenueByCountry(LocalDate startDate, LocalDate endDate) {
        // Return mock data if BigQuery is not configured
        if (bigQuery == null) {
            log.info("Returning mock revenue by country");
            return Flux.just(
                AnalyticsResponse.RevenueByCountry.builder()
                    .country("United States")
                    .revenue(new BigDecimal("25000.00"))
                    .orderCount(120L)
                    .percentage(45.45)
                    .build(),
                AnalyticsResponse.RevenueByCountry.builder()
                    .country("United Kingdom")
                    .revenue(new BigDecimal("15000.00"))
                    .orderCount(75L)
                    .percentage(27.27)
                    .build(),
                AnalyticsResponse.RevenueByCountry.builder()
                    .country("Canada")
                    .revenue(new BigDecimal("10000.00"))
                    .orderCount(50L)
                    .percentage(18.18)
                    .build(),
                AnalyticsResponse.RevenueByCountry.builder()
                    .country("Australia")
                    .revenue(new BigDecimal("5000.00"))
                    .orderCount(25L)
                    .percentage(9.09)
                    .build()
            );
        }
        
        String query = String.format("""
            WITH country_revenue AS (
                SELECT
                    COALESCE(shipping_country, 'Unknown') as country,
                    SUM(total_amount) as revenue,
                    COUNT(DISTINCT order_id) as order_count
                FROM `%s.orders_fact`
                WHERE DATE(order_timestamp) BETWEEN @start_date AND @end_date
                GROUP BY country
            ),
            total_revenue AS (
                SELECT SUM(revenue) as total FROM country_revenue
            )
            SELECT
                cr.country,
                cr.revenue,
                cr.order_count,
                ROUND((cr.revenue * 100.0 / tr.total), 2) as percentage
            FROM country_revenue cr
            CROSS JOIN total_revenue tr
            ORDER BY cr.revenue DESC
            LIMIT 20
            """, dataset);

        QueryJobConfiguration config = QueryJobConfiguration.newBuilder(query)
            .addNamedParameter("start_date", QueryParameterValue.date(startDate.toString()))
            .addNamedParameter("end_date", QueryParameterValue.date(endDate.toString()))
            .build();

        return executeQuery(config)
            .map(row -> AnalyticsResponse.RevenueByCountry.builder()
                .country(row.get("country").getStringValue())
                .revenue(new BigDecimal(row.get("revenue").getDoubleValue()))
                .orderCount(row.get("order_count").getLongValue())
                .percentage(row.get("percentage").getDoubleValue())
                .build());
    }

    public Mono<AnalyticsResponse.RealTimeMetrics> getRealTimeMetrics() {
        // Return mock data if BigQuery is not configured
        if (bigQuery == null) {
            log.info("Returning mock real-time metrics");
            return Mono.just(AnalyticsResponse.RealTimeMetrics.builder()
                .ordersToday(42L)
                .revenueToday(new BigDecimal("8500.00"))
                .ordersThisHour(5L)
                .revenueThisHour(new BigDecimal("950.00"))
                .pendingOrders(8L)
                .processingOrders(15L)
                .averageProcessingTime(120.5)
                .build());
        }
        
        String query = String.format("""
            WITH today_metrics AS (
                SELECT
                    COUNT(DISTINCT order_id) as orders_today,
                    SUM(total_amount) as revenue_today
                FROM `%s.orders_fact`
                WHERE DATE(order_timestamp) = CURRENT_DATE()
            ),
            hour_metrics AS (
                SELECT
                    COUNT(DISTINCT order_id) as orders_this_hour,
                    SUM(total_amount) as revenue_this_hour
                FROM `%s.orders_fact`
                WHERE order_timestamp >= TIMESTAMP_SUB(CURRENT_TIMESTAMP(), INTERVAL 1 HOUR)
            ),
            status_metrics AS (
                SELECT
                    COUNTIF(status = 'PENDING') as pending_orders,
                    COUNTIF(status IN ('PROCESSING', 'CONFIRMED')) as processing_orders
                FROM `%s.orders_fact`
                WHERE DATE(order_timestamp) = CURRENT_DATE()
            ),
            processing_time AS (
                SELECT
                    AVG(TIMESTAMP_DIFF(updated_at, order_timestamp, SECOND)) as avg_processing_seconds
                FROM `%s.orders_fact`
                WHERE status = 'COMPLETED'
                    AND DATE(order_timestamp) = CURRENT_DATE()
            )
            SELECT
                tm.orders_today,
                tm.revenue_today,
                hm.orders_this_hour,
                hm.revenue_this_hour,
                sm.pending_orders,
                sm.processing_orders,
                COALESCE(pt.avg_processing_seconds, 0) as avg_processing_seconds
            FROM today_metrics tm
            CROSS JOIN hour_metrics hm
            CROSS JOIN status_metrics sm
            CROSS JOIN processing_time pt
            """, dataset, dataset, dataset, dataset);

        QueryJobConfiguration config = QueryJobConfiguration.newBuilder(query).build();

        return executeQuery(config)
            .next()
            .map(row -> AnalyticsResponse.RealTimeMetrics.builder()
                .ordersToday(row.get("orders_today").getLongValue())
                .revenueToday(new BigDecimal(row.get("revenue_today").getDoubleValue()))
                .ordersThisHour(row.get("orders_this_hour").getLongValue())
                .revenueThisHour(new BigDecimal(row.get("revenue_this_hour").getDoubleValue()))
                .pendingOrders(row.get("pending_orders").getLongValue())
                .processingOrders(row.get("processing_orders").getLongValue())
                .averageProcessingTime(row.get("avg_processing_seconds").getDoubleValue())
                .build());
    }

    public Mono<AnalyticsResponse.CohortAnalysis> getCohortAnalysis(String cohortMonth) {
        // Return mock data if BigQuery is not configured
        if (bigQuery == null) {
            log.info("Returning mock cohort analysis");
            return Mono.just(AnalyticsResponse.CohortAnalysis.builder()
                .cohortMonth(cohortMonth != null ? cohortMonth : LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM")))
                .cohortSize(100L)
                .retentionRates(Map.of(
                    0, 100.0,
                    1, 65.0,
                    2, 45.0,
                    3, 30.0
                ))
                .lifetimeValue(new BigDecimal("24000.00"))
                .build());
        }
        
        String query = String.format("""
            WITH cohort_base AS (
                SELECT
                    customer_id,
                    MIN(DATE_TRUNC(DATE(order_timestamp), MONTH)) as cohort_month
                FROM `%s.orders_fact`
                GROUP BY customer_id
            ),
            cohort_orders AS (
                SELECT
                    cb.cohort_month,
                    o.customer_id,
                    DATE_DIFF(DATE_TRUNC(DATE(o.order_timestamp), MONTH), cb.cohort_month, MONTH) as month_number,
                    o.total_amount
                FROM cohort_base cb
                JOIN `%s.orders_fact` o ON cb.customer_id = o.customer_id
                WHERE cb.cohort_month = @cohort_month
            ),
            retention AS (
                SELECT
                    month_number,
                    COUNT(DISTINCT customer_id) as retained_customers,
                    SUM(total_amount) as revenue
                FROM cohort_orders
                GROUP BY month_number
            ),
            cohort_size AS (
                SELECT COUNT(DISTINCT customer_id) as size
                FROM cohort_base
                WHERE cohort_month = @cohort_month
            )
            SELECT
                r.month_number,
                r.retained_customers,
                ROUND((r.retained_customers * 100.0 / cs.size), 2) as retention_rate,
                cs.size as cohort_size,
                SUM(r.revenue) OVER (ORDER BY r.month_number) as cumulative_ltv
            FROM retention r
            CROSS JOIN cohort_size cs
            ORDER BY r.month_number
            """, dataset, dataset);

        QueryJobConfiguration config = QueryJobConfiguration.newBuilder(query)
            .addNamedParameter("cohort_month", QueryParameterValue.date(cohortMonth + "-01"))
            .build();

        return executeQuery(config)
            .collectList()
            .map(rows -> {
                Map<Integer, Double> retentionRates = new HashMap<>();
                Long cohortSize = 0L;
                BigDecimal lifetimeValue = BigDecimal.ZERO;

                for (FieldValueList row : rows) {
                    int monthNumber = (int) row.get("month_number").getLongValue();
                    double retentionRate = row.get("retention_rate").getDoubleValue();
                    cohortSize = row.get("cohort_size").getLongValue();
                    lifetimeValue = new BigDecimal(row.get("cumulative_ltv").getDoubleValue());

                    retentionRates.put(monthNumber, retentionRate);
                }

                return AnalyticsResponse.CohortAnalysis.builder()
                    .cohortMonth(cohortMonth)
                    .retentionRates(retentionRates)
                    .cohortSize(cohortSize)
                    .lifetimeValue(lifetimeValue)
                    .build();
            });
    }

    private Flux<FieldValueList> executeQuery(QueryJobConfiguration config) {
        return Mono.fromCallable(() -> {
                log.info("Executing BigQuery query");
                JobId jobId = JobId.newBuilder().setRandomJob().build();
                Job job = bigQuery.create(JobInfo.newBuilder(config).setJobId(jobId).build());
                
                job = job.waitFor();
                if (job == null) {
                    throw new RuntimeException("Job no longer exists");
                }
                if (job.getStatus().getError() != null) {
                    throw new RuntimeException(job.getStatus().getError().toString());
                }
                
                TableResult result = job.getQueryResults();
                log.info("Query executed successfully, returned {} rows", result.getTotalRows());
                return result;
            })
            .subscribeOn(Schedulers.boundedElastic())
            .flatMapMany(result -> Flux.fromIterable(result.iterateAll()));
    }
}
