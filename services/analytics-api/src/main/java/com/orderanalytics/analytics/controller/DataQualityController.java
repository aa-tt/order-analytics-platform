package com.orderanalytics.analytics.controller;

import com.orderanalytics.analytics.dto.AnalyticsResponse;
import com.orderanalytics.analytics.service.DataQualityService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/data-quality")
@RequiredArgsConstructor
@Slf4j
public class DataQualityController {

    private final DataQualityService dataQualityService;

    @GetMapping("/metrics")
    public Mono<AnalyticsResponse.DataQualityMetrics> getDataQualityMetrics(
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        log.info("GET /metrics: date={}", date);
        return dataQualityService.getDataQualityMetrics(date);
    }

    @GetMapping("/dbt-tests")
    public Flux<AnalyticsResponse.DbtTestResult> getDbtTestResults() {
        log.info("GET /dbt-tests");
        return dataQualityService.getDbtTestResults();
    }

    @GetMapping("/freshness")
    public Flux<AnalyticsResponse.DataFreshness> getDataFreshness() {
        log.info("GET /freshness");
        return dataQualityService.getDataFreshness();
    }
}
