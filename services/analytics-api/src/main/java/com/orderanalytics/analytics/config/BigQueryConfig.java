package com.orderanalytics.analytics.config;

import com.google.cloud.bigquery.BigQuery;
import com.google.cloud.bigquery.BigQueryOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@Slf4j
public class BigQueryConfig {

    @Value("${gcp.project-id:}")
    private String projectId;

    @Bean
    @ConditionalOnProperty(name = "bigquery.enabled", havingValue = "true")
    public BigQuery bigQuery() {
        try {
            log.info("Initializing BigQuery with project ID: {}", projectId);
            return BigQueryOptions.newBuilder()
                .setProjectId(projectId)
                .build()
                .getService();
        } catch (Exception e) {
            log.error("Failed to initialize BigQuery: {}", e.getMessage());
            throw e;
        }
    }
}

