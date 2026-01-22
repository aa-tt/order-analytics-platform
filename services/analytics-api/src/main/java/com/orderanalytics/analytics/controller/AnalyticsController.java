package com.orderanalytics.analytics.controller;

import com.orderanalytics.analytics.dto.AnalyticsResponse;
import com.orderanalytics.analytics.service.BigQueryService;
import com.orderanalytics.analytics.service.DataQualityService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@Slf4j
public class AnalyticsController {

    private final BigQueryService bigQueryService;
    private final DataQualityService dataQualityService;

    @GetMapping("/daily-revenue")
    public Flux<AnalyticsResponse.DailyRevenue> getDailyRevenue(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        log.info("GET /daily-revenue: startDate={}, endDate={}", startDate, endDate);
        return bigQueryService.getDailyRevenue(startDate, endDate);
    }

    @GetMapping("/order-status")
    public Flux<AnalyticsResponse.OrderStatusDistribution> getOrderStatusDistribution(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        log.info("GET /order-status: date={}", date);
        return bigQueryService.getOrderStatusDistribution(date);
    }

    @GetMapping("/top-customers")
    public Flux<AnalyticsResponse.TopCustomer> getTopCustomers(
        @RequestParam(defaultValue = "10") int limit
    ) {
        log.info("GET /top-customers: limit={}", limit);
        return bigQueryService.getTopCustomers(limit);
    }

    @GetMapping("/revenue-by-country")
    public Flux<AnalyticsResponse.RevenueByCountry> getRevenueByCountry(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        log.info("GET /revenue-by-country: startDate={}, endDate={}", startDate, endDate);
        return bigQueryService.getRevenueByCountry(startDate, endDate);
    }

    @GetMapping("/realtime")
    public Mono<AnalyticsResponse.RealTimeMetrics> getRealTimeMetrics() {
        log.info("GET /realtime");
        return bigQueryService.getRealTimeMetrics();
    }

    @GetMapping("/cohort")
    public Mono<AnalyticsResponse.CohortAnalysis> getCohortAnalysis(
        @RequestParam String cohortMonth
    ) {
        log.info("GET /cohort: cohortMonth={}", cohortMonth);
        return bigQueryService.getCohortAnalysis(cohortMonth);
    }

    @GetMapping("/health")
    public Mono<String> health() {
        return Mono.just("Analytics API is healthy");
    }
}
