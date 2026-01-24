package com.orderanalytics.shipping.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.config.WebFluxConfigurer;

@Configuration
public class ApplicationConfig implements WebFluxConfigurer {
    // ObjectMapper bean is defined in PubSubConfig
    // WebFlux is auto-configured by Spring Boot
}
