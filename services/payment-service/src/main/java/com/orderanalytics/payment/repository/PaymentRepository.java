package com.orderanalytics.payment.repository;

import com.orderanalytics.payment.model.Payment;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PaymentRepository extends R2dbcRepository<Payment, Long> {
    
    Mono<Payment> findByOrderId(String orderId);
    
    Flux<Payment> findByCustomerId(String customerId);
    
    Mono<Payment> findByTransactionId(String transactionId);
}
