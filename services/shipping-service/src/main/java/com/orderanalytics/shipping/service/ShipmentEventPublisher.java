package com.orderanalytics.shipping.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.cloud.spring.pubsub.core.PubSubTemplate;
import com.orderanalytics.shipping.dto.ShipmentEvent;
import com.orderanalytics.shipping.model.Shipment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShipmentEventPublisher {

    private final PubSubTemplate pubSubTemplate;
    private final ObjectMapper objectMapper;

    @Value("${gcp.pubsub.topic.shipping-events}")
    private String topic;

    public void publishShipmentEvent(Shipment shipment) {
        ShipmentEvent event = ShipmentEvent.builder()
                .orderId(shipment.getOrderId())
                .trackingNumber(shipment.getTrackingNumber())
                .status(shipment.getStatus().name())
                .carrier(shipment.getCarrier())
                .timestamp(LocalDateTime.now())
                .build();

        try {
            String message = objectMapper.writeValueAsString(event);
            pubSubTemplate.publish(topic, message);
            log.info("Published shipment event for order: {}", shipment.getOrderId());
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize shipment event", e);
        }
    }
}
