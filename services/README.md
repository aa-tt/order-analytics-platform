# Order Analytics Platform - Microservices

This document describes the microservices architecture for the order analytics platform, designed to generate real-time order data for analytics and reporting.

## Services Overview

### 1. Payment Service (Port 8082)
Handles payment processing with GCP Pub/Sub event publishing.

**Key Features:**
- Reactive payment processing with WebFlux
- PostgreSQL database with R2DBC
- Publishes payment events to `payment-events` topic
- 90% success rate simulation for realistic data generation
- Transaction tracking and reconciliation

**Endpoints:**
- `POST /api/payments` - Process payment
- `GET /api/payments/order/{orderId}` - Get payment by order ID
- `GET /api/payments/customer/{customerId}` - Get customer payments
- `GET /health` - Health check

**Database Tables:**
- `payments` - Payment records with transaction details

**Events Published:**
- `PAYMENT_INITIATED` - When payment processing starts
- `PAYMENT_COMPLETED` - Successful payment
- `PAYMENT_FAILED` - Failed payment with error details

### 2. Inventory Service (Port 8083)
Manages inventory reservations with a saga-compatible reservation pattern.

**Key Features:**
- Two-phase reservation system (reserve → confirm/release)
- Real-time inventory tracking
- Automatic reservation expiry (15 minutes)
- GCP Pub/Sub event publishing for inventory changes

**Endpoints:**
- `POST /api/inventory/reserve` - Reserve inventory for order
- `POST /api/inventory/confirm/{orderId}/{productId}` - Confirm reservation
- `POST /api/inventory/release/{orderId}/{productId}` - Release reservation
- `GET /health` - Health check

**Database Tables:**
- `inventory` - Product inventory with available/reserved quantities
- `inventory_reservations` - Active reservations with expiry

**Events Published:**
- `INVENTORY_RESERVED` - Inventory reserved for order
- `INVENTORY_CONFIRMED` - Reservation confirmed
- `INVENTORY_RELEASED` - Reservation released/cancelled

### 3. Shipping Service (Port 8084) - TODO
Handles order fulfillment and shipping logistics.

### 4. Order Service (Port 8081) - TODO Enhancement
Main order orchestration service that coordinates the order workflow.

### 5. Saga Coordinator - TODO
Implements the saga pattern for distributed transaction management.

### 6. API Gateway (Port 8080) - TODO Update
Routes requests to appropriate microservices.

## Architecture Patterns

### Event-Driven Architecture
All services publish events to GCP Pub/Sub topics for:
- Real-time analytics data collection
- Service-to-service communication
- Event sourcing and audit trail
- Stream processing with BigQuery

### Saga Pattern
Distributed transactions are managed using choreography-based saga:
1. Order created → Reserve inventory
2. Inventory reserved → Process payment
3. Payment completed → Confirm inventory → Create shipment
4. Any failure → Compensating transactions to rollback

### Technology Stack
- **Framework:** Spring Boot 3.2 with WebFlux (Reactive)
- **Database:** Cloud SQL PostgreSQL with R2DBC
- **Messaging:** GCP Pub/Sub
- **Monitoring:** Spring Actuator + Prometheus metrics
- **Container:** Docker with multi-stage builds

## Building and Running

### Local Development

1. **Start PostgreSQL:**
```bash
docker run -d -p 5432:5432 \
  -e POSTGRES_DB=orders \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  postgres:15
```

2. **Initialize Database:**
```bash
psql -h localhost -U postgres -d orders -f services/payment-service/schema.sql
psql -h localhost -U postgres -d orders -f services/inventory-service/schema.sql
```

3. **Build Services:**
```bash
cd services/payment-service && mvn clean package
cd services/inventory-service && mvn clean package
```

4. **Run Services:**
```bash
# Payment Service
java -jar services/payment-service/target/app.jar

# Inventory Service
java -jar services/inventory-service/target/app.jar
```

### Docker Build

```bash
# Build payment service
cd services/payment-service
docker build -t payment-service:1.0.0 .

# Build inventory service
cd services/inventory-service
docker build -t inventory-service:1.0.0 .
```

### Kubernetes Deployment

Services will be deployed to GKE cluster with:
- Service mesh (Istio) for traffic management
- Horizontal Pod Autoscaling
- Cloud SQL Proxy for database access
- Pub/Sub integration via Workload Identity

## Configuration

### Environment Variables

**Common:**
- `DB_HOST` - PostgreSQL host
- `DB_PORT` - PostgreSQL port (default: 5432)
- `DB_NAME` - Database name (default: orders)
- `DB_USER` - Database user
- `DB_PASSWORD` - Database password
- `GCP_PROJECT_ID` - GCP project ID

**Payment Service:**
- `GCP_PUBSUB_TOPIC_PAYMENT_EVENTS` - Payment events topic name

**Inventory Service:**
- `GCP_PUBSUB_TOPIC_ORDER_EVENTS` - Order events topic name

## Data Flow for Analytics

1. **Order Created** → Published to `order-events` topic
2. **Inventory Reserved** → Published to `order-events` topic
3. **Payment Processed** → Published to `payment-events` topic
4. **Shipment Created** → Published to `order-events` topic

All events flow to:
- BigQuery via Dataflow streaming pipeline
- Real-time dashboards in React UI
- Batch analytics via dbt transformations

## Monitoring and Observability

Each service exposes:
- `/actuator/health` - Health status
- `/actuator/metrics` - Application metrics
- `/actuator/prometheus` - Prometheus-formatted metrics

Metrics include:
- Request rates and latencies
- Database connection pool stats
- Pub/Sub publish success/failure rates
- Business metrics (orders processed, payment success rate, etc.)

## Next Steps

1. Complete shipping service implementation
2. Build saga coordinator for distributed transactions
3. Enhance order service with event publishing
4. Update API Gateway routing
5. Deploy to GKE cluster
6. Configure Dataflow pipeline for BigQuery streaming
7. Build React UI for order submission and analytics visualization
