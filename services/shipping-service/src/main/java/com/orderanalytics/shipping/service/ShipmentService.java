package com.orderanalytics.shipping.service;

import com.orderanalytics.shipping.dto.ShipmentRequest;
import com.orderanalytics.shipping.dto.ShipmentResponse;
import com.orderanalytics.shipping.model.Shipment;
import com.orderanalytics.shipping.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShipmentService {

    private final ShipmentRepository shipmentRepository;
    private final ShipmentEventPublisher eventPublisher;

    public Mono<ShipmentResponse> createShipment(ShipmentRequest request) {
        log.info("Creating shipment for order: {}", request.getOrderId());
        
        Shipment shipment = Shipment.builder()
                .orderId(request.getOrderId())
                .customerId(request.getCustomerId())
                .trackingNumber(generateTrackingNumber())
                .carrier(request.getCarrier() != null ? request.getCarrier() : "STANDARD")
                .shippingMethod(request.getShippingMethod())
                .status(Shipment.ShipmentStatus.PENDING)
                .shippingAddress(request.getShippingAddress())
                .estimatedDelivery(LocalDateTime.now().plusDays(5))
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
        
        return shipmentRepository.save(shipment)
                .doOnSuccess(saved -> {
                    log.info("Shipment created: {}", saved.getId());
                    eventPublisher.publishShipmentEvent(saved);
                })
                .map(ShipmentResponse::fromShipment);
    }

    public Mono<ShipmentResponse> getShipmentByOrderId(String orderId) {
        log.info("Fetching shipment for order: {}", orderId);
        return shipmentRepository.findByOrderId(orderId)
                .map(ShipmentResponse::fromShipment);
    }

    public Flux<ShipmentResponse> getAllShipments() {
        log.info("Fetching all shipments");
        return shipmentRepository.findAll()
                .map(ShipmentResponse::fromShipment);
    }

    public Flux<ShipmentResponse> getShipmentsByCustomerId(String customerId) {
        log.info("Fetching shipments for customer: {}", customerId);
        return shipmentRepository.findByCustomerId(customerId)
                .map(ShipmentResponse::fromShipment);
    }

    public Mono<ShipmentResponse> trackShipment(String trackingNumber) {
        log.info("Tracking shipment: {}", trackingNumber);
        return shipmentRepository.findByTrackingNumber(trackingNumber)
                .map(ShipmentResponse::fromShipment);
    }

    private String generateTrackingNumber() {
        return "SHIP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}
