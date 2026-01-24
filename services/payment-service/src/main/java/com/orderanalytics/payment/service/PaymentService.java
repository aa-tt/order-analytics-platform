package com.orderanalytics.payment.service;

import com.orderanalytics.payment.dto.PaymentEvent;
import com.orderanalytics.payment.dto.PaymentRequest;
import com.orderanalytics.payment.dto.PaymentResponse;
import com.orderanalytics.payment.model.Payment;
import com.orderanalytics.payment.model.Payment.PaymentStatus;
import com.orderanalytics.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentEventPublisher eventPublisher;
    
    public Mono<PaymentResponse> processPayment(PaymentRequest request) {
        return Mono.just(request)
            .flatMap(req -> {
                // Create payment record
                Payment payment = Payment.builder()
                    .orderId(req.getOrderId())
                    .customerId(req.getCustomerId())
                    .amount(req.getAmount())
                    .currency(req.getCurrency())
                    .paymentMethod(req.getPaymentMethod())
                    .status(PaymentStatus.PROCESSING)
                    .transactionId(UUID.randomUUID().toString())
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
                
                return paymentRepository.save(payment);
            })
            .flatMap(this::simulatePaymentProcessing)
            .flatMap(payment -> {
                // Publish payment event
                PaymentEvent event = PaymentEvent.builder()
                    .eventType(payment.getStatus() == PaymentStatus.COMPLETED ? 
                        "PAYMENT_COMPLETED" : "PAYMENT_FAILED")
                    .orderId(payment.getOrderId())
                    .customerId(payment.getCustomerId())
                    .amount(payment.getAmount())
                    .currency(payment.getCurrency())
                    .status(payment.getStatus())
                    .transactionId(payment.getTransactionId())
                    .errorMessage(payment.getErrorMessage())
                    .timestamp(LocalDateTime.now())
                    .build();
                
                return eventPublisher.publishPaymentEvent(event)
                    .thenReturn(payment);
            })
            .map(this::toResponse)
            .doOnSuccess(response -> log.info("Payment processed: {} for order: {}", 
                response.getStatus(), response.getOrderId()))
            .doOnError(error -> log.error("Payment processing failed", error));
    }
    
    private Mono<Payment> simulatePaymentProcessing(Payment payment) {
        // Simulate payment gateway processing with 90% success rate
        return Mono.just(payment)
            .delayElement(java.time.Duration.ofMillis(100))
            .map(p -> {
                double random = Math.random();
                if (random < 0.9) {
                    p.setStatus(PaymentStatus.COMPLETED);
                    p.setUpdatedAt(LocalDateTime.now());
                } else {
                    p.setStatus(PaymentStatus.FAILED);
                    p.setErrorMessage("Insufficient funds");
                    p.setUpdatedAt(LocalDateTime.now());
                }
                return p;
            })
            .flatMap(paymentRepository::save);
    }
    
    public Mono<PaymentResponse> getPaymentByOrderId(String orderId) {
        return paymentRepository.findByOrderId(orderId)
            .map(this::toResponse);
    }
    
    public Flux<PaymentResponse> getAllPayments() {
        return paymentRepository.findAll()
            .map(this::toResponse);
    }
    
    public Flux<PaymentResponse> getPaymentsByCustomerId(String customerId) {
        return paymentRepository.findByCustomerId(customerId)
            .map(this::toResponse);
    }
    
    private PaymentResponse toResponse(Payment payment) {
        return PaymentResponse.builder()
            .id(payment.getId())
            .orderId(payment.getOrderId())
            .customerId(payment.getCustomerId())
            .amount(payment.getAmount())
            .currency(payment.getCurrency())
            .status(payment.getStatus())
            .transactionId(payment.getTransactionId())
            .errorMessage(payment.getErrorMessage())
            .createdAt(payment.getCreatedAt())
            .build();
    }
}
