package com.orderanalytics.saga.model;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class SagaState {
    private String correlationId;
    private String orderId;
    private String step;
    private String reservationId;
    private String paymentId;
    private String shipmentId;
}
