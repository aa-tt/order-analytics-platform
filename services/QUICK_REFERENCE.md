# Quick Reference - Reactive Microservices

## Service Ports

| Service | Port | Purpose |
|---------|------|---------|
| Order Service | 8081 | Create and manage orders |
| Payment Service | 8082 | Process payments |
| Inventory Service | 8083 | Manage stock |
| Shipping Service | 8084 | Create shipments |
| Saga Coordinator | 8085 | Orchestrate transactions |
| API Gateway | 8080 | Route requests |

## Event Types

### Order Events (order-events topic)
```
ORDER_CREATED         - New order initiated
ORDER_CONFIRMED       - Saga completed successfully
ORDER_SHIPPED         - Shipment created
ORDER_CANCELLED       - Compensation executed
ORDER_FAILED          - Saga failed
```

### Payment Events (payment-events topic)
```
PAYMENT_PROCESSING    - Payment initiated
PAYMENT_COMPLETED     - Payment successful
PAYMENT_FAILED        - Payment declined
PAYMENT_REFUNDED      - Refund completed (compensation)
```

### Inventory Events (order-events topic)
```
INVENTORY_RESERVED            - Stock reserved
INVENTORY_CONFIRMED           - Reservation confirmed
INVENTORY_RELEASED            - Stock released (compensation)
INVENTORY_RESERVATION_FAILED  - Not enough stock
```

### Shipment Events (order-events topic)
```
SHIPMENT_CREATED      - Shipment initiated
SHIPMENT_IN_TRANSIT   - Package shipped
SHIPMENT_DELIVERED    - Delivered to customer
SHIPMENT_FAILED       - Shipment creation failed
```

## Key API Endpoints

### Order Service (8081)
```bash
# Create order
POST /api/v1/orders
{
  "customerId": "CUST-001",
  "customerEmail": "test@example.com",
  "productId": "PROD-101",
  "productName": "Laptop",
  "quantity": 1,
  "unitPrice": 999.99,
  "shippingAddress": "123 Main St"
}

# Get order
GET /api/v1/orders/{orderId}

# Get customer orders
GET /api/v1/orders/customer/{customerId}

# Saga endpoints (called by coordinator)
PUT /api/v1/orders/saga/status?correlationId={id}&status=CONFIRMED
PUT /api/v1/orders/saga/payment?correlationId={id}&paymentId={paymentId}
PUT /api/v1/orders/saga/reservation?correlationId={id}&reservationId={resId}
PUT /api/v1/orders/saga/shipment?correlationId={id}&shipmentId={shipId}
PUT /api/v1/orders/saga/cancel?correlationId={id}&reason={reason}
```

### Payment Service (8082)
```bash
# Process payment
POST /api/v1/payments
{
  "orderId": "ORD-12345",
  "amount": 999.99
}

# Get payment
GET /api/v1/payments/{paymentId}

# Refund (compensation)
PUT /api/v1/payments/refund
{
  "paymentId": "PAY-12345"
}
```

### Inventory Service (8083)
```bash
# Reserve inventory
POST /api/v1/inventory/reserve
{
  "orderId": "ORD-12345",
  "productId": "PROD-101",
  "quantity": 1
}

# Confirm reservation
PUT /api/v1/inventory/confirm
{
  "orderId": "ORD-12345"
}

# Release reservation (compensation)
PUT /api/v1/inventory/release
{
  "reservationId": "RES-12345"
}

# Check availability
GET /api/v1/inventory/check?productId=PROD-101&quantity=1
```

### Shipping Service (8084)
```bash
# Create shipment
POST /api/v1/shipments
{
  "orderId": "ORD-12345",
  "correlationId": "uuid",
  "shippingAddress": "123 Main St",
  "carrier": "FedEx"
}

# Track shipment
GET /api/v1/shipments/track/{trackingNumber}

# Update status
PUT /api/v1/shipments/status?shipmentId={id}&status=DELIVERED
```

## Saga Flow

```
1. User creates order
   ↓
2. Order Service publishes ORDER_CREATED
   ↓
3. Saga Coordinator → Inventory Service (reserve)
   ↓
4. Inventory publishes INVENTORY_RESERVED
   ↓
5. Saga Coordinator → Payment Service (charge)
   ↓
6. Payment publishes PAYMENT_COMPLETED
   ↓
7. Saga Coordinator → Inventory Service (confirm)
   ↓
8. Saga Coordinator → Shipping Service (create)
   ↓
9. Shipping publishes SHIPMENT_CREATED
   ↓
10. Saga Coordinator → Order Service (update)
    ↓
11. Order status: SHIPPED ✅
```

## Compensation (Failure)

```
If ANY step fails:
  ↓
1. Saga Coordinator detects failure
   ↓
2. Execute compensation in REVERSE order:
   - Cancel shipment (if created)
   - Refund payment (if charged)
   - Release inventory (if reserved)
   - Cancel order
   ↓
3. Order status: FAILED ❌
```

## Kubernetes Commands

```bash
# Deploy all services
kubectl apply -f kubernetes/base/

# Check pods
kubectl get pods -n order-platform

# Check services
kubectl get svc -n order-platform

# View logs
kubectl logs -f deployment/order-service -n order-platform
kubectl logs -f deployment/saga-coordinator -n order-platform

# Port forward for testing
kubectl port-forward -n order-platform svc/order-service 8081:8081
kubectl port-forward -n order-platform svc/saga-coordinator 8085:8085

# Scale service
kubectl scale deployment order-service --replicas=5 -n order-platform

# Check HPA status
kubectl get hpa -n order-platform

# Restart deployment
kubectl rollout restart deployment/order-service -n order-platform

# Check events
kubectl get events -n order-platform --sort-by='.lastTimestamp'
```

## Database Queries

```sql
-- Check recent orders
SELECT order_id, status, created_at FROM orders ORDER BY created_at DESC LIMIT 10;

-- Check saga progress
SELECT order_id, status, payment_id, reservation_id, shipment_id, correlation_id
FROM orders WHERE correlation_id = 'your-correlation-id';

-- Check inventory reservations
SELECT * FROM inventory_reservations WHERE status = 'RESERVED';

-- Check payment success rate
SELECT status, COUNT(*) FROM payments GROUP BY status;

-- Check pending shipments
SELECT * FROM shipments WHERE status = 'PENDING';
```

## Monitoring

```bash
# Prometheus metrics
curl http://localhost:8081/actuator/prometheus

# Health check
curl http://localhost:8081/actuator/health

# Liveness
curl http://localhost:8081/actuator/health/liveness

# Readiness
curl http://localhost:8081/actuator/health/readiness

# Info endpoint
curl http://localhost:8081/actuator/info
```

## GCP Pub/Sub Commands

```bash
# List topics
gcloud pubsub topics list

# Publish test message
gcloud pubsub topics publish order-events --message='{"eventType":"ORDER_CREATED","orderId":"TEST-001"}'

# Pull messages
gcloud pubsub subscriptions pull order-events-sub --limit=5

# Check subscription backlog
gcloud pubsub subscriptions describe order-events-sub
```

## Troubleshooting

### Service won't start
```bash
# Check logs
kubectl logs -f deployment/order-service -n order-platform

# Check events
kubectl describe pod <pod-name> -n order-platform

# Check resource usage
kubectl top pods -n order-platform
```

### Database connection issues
```bash
# Check Cloud SQL Proxy logs
kubectl logs <pod-name> -c cloud-sql-proxy -n order-platform

# Verify Workload Identity
gcloud iam service-accounts get-iam-policy gke-workload@PROJECT_ID.iam.gserviceaccount.com
```

### Saga not progressing
```bash
# Check saga coordinator logs
kubectl logs -f deployment/saga-coordinator -n order-platform

# Check Pub/Sub subscription
gcloud pubsub subscriptions describe order-events-sub

# Verify event publishing
SELECT * FROM orders WHERE correlation_id = 'your-correlation-id';
```

### High latency
```bash
# Check HPA status
kubectl get hpa -n order-platform

# Check database connections
SELECT count(*) FROM pg_stat_activity WHERE datname = 'orders';

# Check Pub/Sub message age
gcloud pubsub subscriptions describe order-events-sub --format="get(oldestUnackedMessageAge)"
```

## Environment Variables

```bash
# Database (all services)
DB_HOST=127.0.0.1
DB_PORT=5432
DB_NAME=orders
DB_USER=postgres
DB_PASSWORD=CHANGE_ME_IN_PRODUCTION

# GCP (all services)
GCP_PROJECT_ID=order-analytics-platform

# Pub/Sub Topics
ORDER_EVENTS_TOPIC=order-events
PAYMENT_EVENTS_TOPIC=payment-events

# Service URLs (saga coordinator)
ORDER_SERVICE_URL=http://order-service:8081
PAYMENT_SERVICE_URL=http://payment-service:8082
INVENTORY_SERVICE_URL=http://inventory-service:8083
SHIPPING_SERVICE_URL=http://shipping-service:8084
```

## Testing Saga

```bash
# 1. Create order
ORDER_RESPONSE=$(curl -X POST http://localhost:8081/api/v1/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "CUST-TEST",
    "customerEmail": "test@example.com",
    "productId": "PROD-101",
    "productName": "Test Product",
    "quantity": 1,
    "unitPrice": 99.99,
    "shippingAddress": "Test Address"
  }')

# 2. Extract correlation ID
CORRELATION_ID=$(echo $ORDER_RESPONSE | jq -r '.correlationId')

# 3. Watch saga progress
watch -n 1 "psql -h 127.0.0.1 -U postgres -d orders -c \"SELECT order_id, status, payment_id, reservation_id, shipment_id FROM orders WHERE correlation_id = '$CORRELATION_ID'\""

# 4. Check logs
kubectl logs -f deployment/saga-coordinator -n order-platform | grep $CORRELATION_ID
```

## Performance Benchmarks

```bash
# Load test with Apache Bench
ab -n 1000 -c 10 -p order.json -T application/json http://localhost:8081/api/v1/orders

# Load test with wrk
wrk -t4 -c100 -d30s --latency http://localhost:8081/api/v1/orders

# Monitor metrics during load test
watch -n 1 'kubectl top pods -n order-platform'
```

## Useful Aliases

```bash
# Add to ~/.zshrc or ~/.bashrc
alias k='kubectl'
alias kgp='kubectl get pods -n order-platform'
alias kgs='kubectl get svc -n order-platform'
alias klf='kubectl logs -f -n order-platform'
alias kdp='kubectl describe pod -n order-platform'
alias kpf='kubectl port-forward -n order-platform'
alias kex='kubectl exec -it -n order-platform'
```

## Documentation Links

- **Architecture**: `/services/REACTIVE_ARCHITECTURE.md`
- **Implementation**: `/services/IMPLEMENTATION_SUMMARY.md`
- **Kubernetes**: `/kubernetes/ARCHITECTURE.md`
- **Shipping Service**: `/services/shipping-service/README.md`
- **CDC Setup**: `/services/cdc-setup.sql`
