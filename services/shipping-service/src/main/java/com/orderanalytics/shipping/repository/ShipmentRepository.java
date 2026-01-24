package com.orderanalytics.shipping.repository;

import com.orderanalytics.shipping.model.Shipment;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public interface ShipmentRepository extends R2dbcRepository<Shipment, Long> {
    
    Mono<Shipment> findByOrderId(String orderId);
    
    Flux<Shipment> findByCustomerId(String customerId);
    
    Mono<Shipment> findByTrackingNumber(String trackingNumber);
}
