package com.orderanalytics.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.orderanalytics.order.dto.OrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class OrderEventPublisher {

    private final PubSubTemplate pubSubTemplate;
    private final ObjectMapper objectMapper;
    
    @Value("${gcp.pubsub.topic.order-events:order-events}")
    private String orderEventsTopic;
    
    public Mono<Void> publishOrderEvent(OrderEvent event) {
        return Mono.fromCallable(() -> {
            event.setEventId(UUID.randomUUID().toString());
            String message = objectMapper.writeValueAsString(event);
            pubSubTemplate.publish(orderEventsTopic, message);
            log.info("Published order event: {} for order: {} (correlation: {})", 
                event.getEventType(), event.getOrderId(), event.getCorrelationId());
            return null;
        }).then();
    }
}
