package com.orderanalytics.payment.dto;

import com.orderanalytics.payment.model.Payment.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentEvent {

    private String eventId;
    private String eventType; // PAYMENT_INITIATED, PAYMENT_COMPLETED, PAYMENT_FAILED
    private String orderId;
    private String customerId;
    private BigDecimal amount;
    private String currency;
    private PaymentStatus status;
    private String transactionId;
    private String errorMessage;
    private LocalDateTime timestamp;
}
