# Order Analytics Platform - Reactive Microservices Architecture

## Overview

This document describes the **event-driven, reactive microservices architecture** implemented for the Order Analytics Platform, following the same patterns and principles from the `reactive-order-processing` reference implementation.

## Architecture Diagram

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                         API Gateway (Spring Cloud Gateway)                   │
│                    Rate Limiting + Circuit Breaker + JWT Auth                │
└────────────────────────────┬────────────────────────────────────────────────┘
                             │
              ┌──────────────┼──────────────┬──────────────┬────────────┐
              │              │              │              │            │
     ┌────────▼───────┐ ┌───▼──────┐ ┌─────▼──────┐ ┌────▼─────┐ ┌───▼────────┐
     │ Order Service  │ │ Payment  │ │ Inventory  │ │ Shipping │ │   Saga     │
     │   (Port 8081)  │ │ Service  │ │  Service   │ │ Service  │ │Coordinator │
     │                │ │(Port 8082)│ │(Port 8083) │ │(Port 8084│ │(Port 8085) │
     └───────┬────────┘ └────┬─────┘ └─────┬──────┘ └────┬─────┘ └─────┬──────┘
             │               │              │             │             │
             │               └──────────────┼─────────────┴─────────────┘
             │                              │
             │         ┌────────────────────┴────────────────────┐
             │         │                                          │
     ┌───────▼─────────▼──────┐                         ┌────────▼──────────┐
     │   Cloud SQL PostgreSQL  │                         │   GCP Pub/Sub     │
     │   (Transactional Data)  │                         │  (Event Streaming) │
     │                         │                         │                   │
     │  - orders               │                         │  - order-events   │
     │  - payments             │                         │  - payment-events │
     │  - inventory            │                         │  - cdc-events     │
     │  - shipments            │                         │                   │
     └─────────┬───────────────┘                         └─────────┬─────────┘
               │                                                   │
               │                                                   │
        ┌──────▼───────┐                                   ┌──────▼────────┐
        │   Debezium   │                                   │   Dataflow    │
        │ CDC Connector│───────────────────────────────────│  CDC Pipeline │
        └──────────────┘                                   └───────┬───────┘
                                                                   │
                                                           ┌───────▼────────┐
                                                           │   BigQuery     │
                                                           │  (Analytics)   │
                                                           │                │
                                                           │ - cdc_orders   │
                                                           │ - cdc_payments │
                                                           │ - cdc_inventory│
                                                           └────────────────┘

┌─────────────────────────────────────────────────────────────────────────────┐
│                         Observability Stack                                  │
├─────────────────────────────────────────────────────────────────────────────┤
│  Prometheus ───► Grafana Dashboards                                         │
│  Jaeger     ───► Distributed Tracing                                        │
│  Actuator   ───► Health Checks + Metrics                                    │
└─────────────────────────────────────────────────────────────────────────────┘
```

## Technology Stack

### Core Frameworks
- **Spring Boot 3.2**: Modern Java framework with native performance
- **Spring WebFlux**: Reactive, non-blocking web stack
- **R2DBC**: Reactive database connectivity (no thread blocking)
- **Project Reactor**: Reactive programming library (Mono/Flux)

### Messaging & Events
- **GCP Pub/Sub**: Managed message queue for event-driven communication
- **Debezium**: Change Data Capture from PostgreSQL
- **Apache Beam/Dataflow**: Stream processing to BigQuery

### Resilience & Circuit Breaking
- **Resilience4j**: Circuit breaker, retry, rate limiter patterns
- **Spring Cloud Gateway**: API gateway with rate limiting

### Observability
- **Micrometer**: Application metrics
- **Prometheus**: Metrics collection and alerting
- **Grafana**: Dashboards and visualization
- **Jaeger/Zipkin**: Distributed tracing
- **Spring Actuator**: Health checks and endpoints

### Container & Orchestration
- **Docker**: Multi-stage builds for all services
- **Kubernetes (GKE)**: Container orchestration
- **Helm**: Package management
- **Cloud SQL Proxy**: Secure database connections

## Communication Patterns

### 1. Event-Driven Architecture

All services communicate asynchronously via **GCP Pub/Sub** events:

```java
// Publishing events (all services)
@Service
public class OrderEventPublisher {
    private final PubSubTemplate pubSubTemplate;
    
    public Mono<Void> publishOrderEvent(OrderEvent event) {
        return Mono.fromCallable(() -> {
            event.setEventId(UUID.randomUUID().toString());
            String message = objectMapper.writeValueAsString(event);
            pubSubTemplate.publish("order-events", message);
            return null;
        }).then();
    }
}
```

**Key Events:**
- `ORDER_CREATED` - Order service creates new order
- `INVENTORY_RESERVED` - Inventory service reserves stock
- `PAYMENT_COMPLETED` - Payment service processes payment
- `SHIPMENT_CREATED` - Shipping service creates shipment
- `ORDER_SHIPPED` - Final saga step completed

### 2. Saga Pattern (Choreography-Based)

The **Saga Coordinator** orchestrates distributed transactions across services:

```
Order Created
     │
     ▼
Reserve Inventory ──────► INVENTORY_RESERVED
     │                           │
     │ ◄──────────────────────────┘
     ▼
Process Payment ─────────► PAYMENT_COMPLETED
     │                           │
     │ ◄──────────────────────────┘
     ▼
Confirm Inventory
     │
     ▼
Create Shipment ─────────► SHIPMENT_CREATED
     │                           │
     │ ◄──────────────────────────┘
     ▼
Confirm Order (SUCCESS!)

If ANY step fails:
     │
     ▼
Execute Compensation:
  - Refund payment
  - Release inventory
  - Cancel shipment
  - Mark order FAILED
```

**Saga Coordinator Implementation:**
```java
@Service
public class SagaCoordinatorService {
    
    @ServiceActivator(inputChannel = "orderEventsChannel")
    public void handleOrderEvent(@Payload String message) {
        Map<String, Object> event = objectMapper.readValue(message, Map.class);
        String eventType = event.get("eventType");
        
        switch (eventType) {
            case "ORDER_CREATED" -> handleOrderCreated(event);
            case "INVENTORY_RESERVED" -> handleInventoryReserved(event);
            case "PAYMENT_COMPLETED" -> handlePaymentCompleted(event);
            case "SHIPMENT_CREATED" -> handleShipmentCreated(event);
            // Compensation
            case "PAYMENT_FAILED" -> compensateInventory();
            case "SHIPMENT_FAILED" -> compensatePaymentAndInventory();
        }
    }
}
```

### 3. Reactive Programming (Non-Blocking I/O)

All database and network operations use **reactive streams** for backpressure handling:

```java
@Service
public class OrderService {
    private final OrderRepository orderRepository; // R2DBC reactive
    
    public Mono<OrderResponse> createOrder(CreateOrderRequest request) {
        return orderRepository.save(order)
            .flatMap(savedOrder -> eventPublisher.publishOrderEvent(event)
                .thenReturn(savedOrder))
            .map(this::toOrderResponse)
            .transformDeferred(CircuitBreakerOperator.of(circuitBreaker))
            .doOnError(error -> log.error("Failed to create order", error));
    }
}
```

**Benefits:**
- **No thread blocking**: Handles thousands of concurrent requests with few threads
- **Backpressure**: Automatic flow control prevents overwhelm
- **Composable**: Chain operations with `flatMap`, `map`, `zip`
- **Error handling**: Declarative retry, fallback, circuit breaking

### 4. Circuit Breaker Pattern

Each service implements **circuit breakers** to prevent cascading failures:

```java
@Configuration
public class ApplicationConfig {
    
    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry() {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
            .slidingWindowSize(10)
            .failureRateThreshold(50.0f)  // Open circuit at 50% failure
            .waitDurationInOpenState(Duration.ofSeconds(10))
            .permittedNumberOfCallsInHalfOpenState(3)
            .build();
        return CircuitBreakerRegistry.of(config);
    }
}

// Usage in service
return orderRepository.save(order)
    .transformDeferred(CircuitBreakerOperator.of(circuitBreaker));
```

**Circuit States:**
- **CLOSED**: Normal operation, requests flow through
- **OPEN**: Too many failures, requests rejected immediately  
- **HALF_OPEN**: Testing if service recovered

## Service Details

### Order Service (Port 8081)

**Responsibilities:**
- Create new orders
- Track order lifecycle
- Coordinate with saga coordinator
- Publish ORDER_* events

**Key Endpoints:**
```
POST   /api/v1/orders              - Create order
GET    /api/v1/orders/{orderId}    - Get order
GET    /api/v1/orders/customer/{id} - Customer orders
PUT    /api/v1/orders/saga/status  - Update from saga
```

**Events Published:**
- `ORDER_CREATED` - When customer places order
- `ORDER_CONFIRMED` - When all saga steps complete
- `ORDER_SHIPPED` - When shipment is created
- `ORDER_CANCELLED` - Compensation executed

### Payment Service (Port 8082)

**Responsibilities:**
- Process payments
- Simulate 90% success rate (for analytics data)
- Handle refunds (compensation)
- Publish PAYMENT_* events

**Key Endpoints:**
```
POST   /api/v1/payments           - Process payment
GET    /api/v1/payments/{id}      - Get payment
PUT    /api/v1/payments/refund    - Refund (compensation)
```

**Events Published:**
- `PAYMENT_PROCESSING` - Payment initiated
- `PAYMENT_COMPLETED` - Payment successful
- `PAYMENT_FAILED` - Payment declined

### Inventory Service (Port 8083)

**Responsibilities:**
- Reserve inventory (two-phase)
- Confirm or release reservations
- Track stock levels
- Publish INVENTORY_* events

**Key Endpoints:**
```
POST   /api/v1/inventory/reserve  - Reserve stock
PUT    /api/v1/inventory/confirm  - Confirm reservation
PUT    /api/v1/inventory/release  - Release (compensation)
GET    /api/v1/inventory/check    - Check availability
```

**Events Published:**
- `INVENTORY_RESERVED` - Stock reserved for order
- `INVENTORY_CONFIRMED` - Reservation confirmed
- `INVENTORY_RELEASED` - Stock released (compensation)
- `INVENTORY_RESERVATION_FAILED` - Not enough stock

### Shipping Service (Port 8084)

**Responsibilities:**
- Create shipments
- Generate tracking numbers
- Update shipment status
- Publish SHIPMENT_* events

**Key Endpoints:**
```
POST   /api/v1/shipments                     - Create shipment
GET    /api/v1/shipments/{id}                - Get shipment
GET    /api/v1/shipments/track/{trackingNum} - Track shipment
PUT    /api/v1/shipments/status              - Update status
```

**Events Published:**
- `SHIPMENT_CREATED` - Shipment initiated
- `SHIPMENT_IN_TRANSIT` - Package shipped
- `SHIPMENT_DELIVERED` - Delivered to customer

### Saga Coordinator (Port 8085)

**Responsibilities:**
- Listen to all service events
- Orchestrate multi-step transactions
- Execute compensation on failures
- Maintain saga state

**Saga Steps:**
1. **ORDER_CREATED** → Call Inventory Service to reserve
2. **INVENTORY_RESERVED** → Call Payment Service to charge
3. **PAYMENT_COMPLETED** → Call Shipping Service to create shipment
4. **SHIPMENT_CREATED** → Call Order Service to confirm

**Compensation (Reverse Order):**
1. **SHIPMENT_FAILED** → Refund payment + Release inventory
2. **PAYMENT_FAILED** → Release inventory
3. **INVENTORY_FAILED** → Cancel order

## API Gateway

**Spring Cloud Gateway** provides:
- **Routing**: Forwards requests to appropriate services
- **Rate Limiting**: Token bucket algorithm (100 req/min per user)
- **Circuit Breaking**: Prevent calling unhealthy services
- **JWT Authentication**: Validate tokens
- **Request/Response transformation**

**Configuration:**
```yaml
spring:
  cloud:
    gateway:
      routes:
      - id: order-service
        uri: http://order-service:8081
        predicates:
        - Path=/api/v1/orders/**
        filters:
        - name: RequestRateLimiter
          args:
            redis-rate-limiter.replenishRate: 50
            redis-rate-limiter.burstCapacity: 100
        - name: CircuitBreaker
          args:
            name: orderServiceCircuitBreaker
            fallbackUri: forward:/fallback
```

## Observability & Monitoring

### Metrics (Prometheus + Grafana)

**Exposed Metrics:**
```
# HTTP Requests
http_server_requests_seconds_count{uri="/api/v1/orders",status="200"}
http_server_requests_seconds_sum

# Circuit Breaker
resilience4j_circuitbreaker_state{name="orderService",state="closed"}

# Database
r2dbc_pool_acquired_connections
r2dbc_pool_idle_connections

# JVM
jvm_memory_used_bytes
jvm_gc_pause_seconds
```

**Grafana Dashboards:**
- Order service latency (P50, P95, P99)
- Success/failure rates by service
- Circuit breaker states
- Database connection pool utilization
- JVM memory and GC metrics

### Distributed Tracing (Jaeger/Zipkin)

**Trace Context Propagation:**
```java
// Automatic trace context via Micrometer Tracing
@GetMapping
public Mono<OrderResponse> getOrder(@PathVariable String orderId) {
    return orderService.getOrderById(orderId);  // Trace ID auto-propagated
}
```

**Trace Visualization:**
```
Order Request (API Gateway)
  └─> Order Service.getOrder() [50ms]
       └─> PostgreSQL Query [20ms]
       └─> Pub/Sub Publish [10ms]
            └─> Saga Coordinator.handleEvent() [5ms]
                 └─> Inventory Service.reserve() [30ms]
```

### Health Checks

**Liveness Probe:**
```yaml
livenessProbe:
  httpGet:
    path: /actuator/health/liveness
    port: 8081
  initialDelaySeconds: 30
  periodSeconds: 10
```

**Readiness Probe:**
```yaml
readinessProbe:
  httpGet:
    path: /actuator/health/readiness
    port: 8081
  initialDelaySeconds: 15
  periodSeconds: 5
```

## Kubernetes Deployment

### Namespace
```yaml
apiVersion: v1
kind: Namespace
metadata:
  name: order-platform
  labels:
    istio-injection: enabled  # Service mesh
```

### Service Deployment Pattern

All services follow this pattern:

1. **Deployment** with Cloud SQL Proxy sidecar
2. **Service** (ClusterIP for internal communication)
3. **ConfigMap** for application.yml
4. **Secret** for database credentials
5. **HorizontalPodAutoscaler** (2-10 replicas)
6. **PodDisruptionBudget** (min 1 replica available)

**Example (Order Service):**
```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: order-service
  namespace: order-platform
spec:
  replicas: 2
  template:
    spec:
      serviceAccountName: gke-workload-sa
      containers:
      - name: order-service
        image: order-service:latest
        ports:
        - containerPort: 8081
        env:
        - name: SPRING_R2DBC_URL
          value: r2dbc:postgresql://127.0.0.1:5432/orders
        resources:
          requests:
            memory: "512Mi"
            cpu: "250m"
          limits:
            memory: "1Gi"
            cpu: "500m"
      - name: cloud-sql-proxy
        image: gcr.io/cloud-sql-connectors/cloud-sql-proxy:latest
        args:
        - "--port=5432"
        - "order-analytics-platform:asia-south1:order-db-dev"
---
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata:
  name: order-service-hpa
spec:
  scaleTargetRef:
    apiVersion: apps/v1
    kind: Deployment
    name: order-service
  minReplicas: 2
  maxReplicas: 10
  metrics:
  - type: Resource
    resource:
      name: cpu
      target:
        type: Utilization
        averageUtilization: 70
```

## CDC Pipeline (Database → BigQuery)

### Flow

```
PostgreSQL Write
     │
     ▼
Write-Ahead Log (WAL)
     │
     ▼
Debezium Connector (reads WAL)
     │
     ▼
Parse change events
     │
     ▼
Publish to Pub/Sub (cdc-events topic)
     │
     ▼
Dataflow Pipeline (Apache Beam)
     │
     ▼
Transform & Route by table
     │
     ▼
BigQuery Tables (cdc_orders, cdc_payments, etc.)
```

### Benefits

- **Real-time analytics**: Sub-second latency
- **Complete audit trail**: Every database change captured
- **No application changes**: Works at database level
- **Scalable**: Dataflow auto-scales based on backlog

## Deployment Guide

### Prerequisites
```bash
# GCP project configured
export PROJECT_ID=order-analytics-platform
export REGION=asia-south1

# Kubernetes cluster running
gcloud container clusters get-credentials order-platform-dev --region=$REGION
```

### Step 1: Deploy Infrastructure
```bash
cd terraform
terraform init
terraform apply -var-file=environments/dev/terraform.tfvars
```

### Step 2: Setup Database
```bash
cd ../scripts
./setup-database.sh
```

This initializes:
- Database schemas for all services
- Logical replication for CDC
- Service users with permissions
- Sample data

### Step 3: Deploy Services
```bash
./deploy-services.sh
```

This deploys:
- All microservices with Cloud SQL Proxy
- Debezium CDC connector
- Configures Workload Identity

### Step 4: Deploy CDC Pipeline
```bash
cd ../dataflow
./deploy-cdc-pipeline.sh
```

### Step 5: Deploy Observability
```bash
cd ../kubernetes
kubectl apply -f monitoring/
```

### Step 6: Verify
```bash
# Check pods
kubectl get pods -n order-platform

# Check services
kubectl get svc -n order-platform

# Test order creation
curl -X POST http://<API_GATEWAY_IP>/api/v1/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "CUST-001",
    "customerEmail": "test@example.com",
    "productId": "PROD-101",
    "productName": "Laptop",
    "quantity": 1,
    "unitPrice": 999.99,
    "shippingAddress": "123 Main St"
  }'

# Check logs
kubectl logs -f deployment/saga-coordinator -n order-platform
```

## Comparison with reactive-order-processing

| Feature | reactive-order-processing | order-analytics-platform |
|---------|---------------------------|--------------------------|
| **Framework** | Spring WebFlux | Spring WebFlux ✓ |
| **Database** | PostgreSQL + R2DBC | Cloud SQL PostgreSQL + R2DBC ✓ |
| **Messaging** | Kafka | GCP Pub/Sub (managed) |
| **CDC** | Debezium → Kafka → Elasticsearch | Debezium → Pub/Sub → BigQuery ✓ |
| **Saga Pattern** | Choreography | Choreography ✓ |
| **Circuit Breaker** | Resilience4j | Resilience4j ✓ |
| **API Gateway** | Spring Cloud Gateway | Spring Cloud Gateway ✓ |
| **Tracing** | Jaeger | Jaeger/Zipkin ✓ |
| **Metrics** | Prometheus + Grafana | Prometheus + Grafana ✓ |
| **Service Mesh** | Istio | Istio (optional) ✓ |
| **Container** | Kubernetes (Kind) | GKE ✓ |
| **Cloud** | Self-hosted | GCP Managed Services ✓ |

## Next Steps

1. **Complete Helm Charts**: Create charts for inventory and shipping services
2. **API Gateway Implementation**: Deploy Spring Cloud Gateway with routing
3. **Observability Stack**: Deploy Prometheus, Grafana, Jaeger to GKE
4. **Service Mesh**: Enable Istio for mTLS and advanced traffic management
5. **Load Testing**: Test saga compensation with failure injection
6. **CI/CD**: Setup GitHub Actions for automated deployments

## References

- [reactive-order-processing README](../../../reactive-order-processing/k8s/README.md)
- [Spring WebFlux Documentation](https://docs.spring.io/spring-framework/reference/web/webflux.html)
- [Saga Pattern](https://microservices.io/patterns/data/saga.html)
- [Resilience4j](https://resilience4j.readme.io/)
- [GCP Pub/Sub](https://cloud.google.com/pubsub/docs)
