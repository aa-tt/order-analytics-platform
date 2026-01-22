package com.orderanalytics.payment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.orderanalytics.payment.dto.PaymentEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentEventPublisher {

    private final PubSubTemplate pubSubTemplate;
    private final ObjectMapper objectMapper;
    
    @Value("${gcp.pubsub.topic.payment-events:payment-events}")
    private String paymentEventsTopic;
    
    public Mono<Void> publishPaymentEvent(PaymentEvent event) {
        return Mono.fromCallable(() -> {
            event.setEventId(UUID.randomUUID().toString());
            String message = objectMapper.writeValueAsString(event);
            pubSubTemplate.publish(paymentEventsTopic, message);
            log.info("Published payment event: {} for order: {}", event.getEventType(), event.getOrderId());
            return null;
        }).then();
    }
}
