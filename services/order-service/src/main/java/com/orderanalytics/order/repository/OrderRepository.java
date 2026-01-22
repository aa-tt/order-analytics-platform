package com.orderanalytics.order.repository;

import com.orderanalytics.order.model.Order;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public interface OrderRepository extends ReactiveCrudRepository<Order, Long> {
    
    Mono<Order> findByOrderId(String orderId);
    
    Mono<Order> findByCorrelationId(String correlationId);
    
    Flux<Order> findByCustomerId(String customerId);
    
    Flux<Order> findByStatus(Order.OrderStatus status);
    
    @Query("SELECT * FROM orders WHERE customer_id = :customerId ORDER BY created_at DESC LIMIT :limit")
    Flux<Order> findRecentOrdersByCustomer(String customerId, int limit);
}
