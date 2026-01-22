# UI Integration Complete

## Overview

The UI now fully integrates with both the **Analytics API** (BigQuery) and **Reactive Order Services** (operational processing).

React UI
  ├─→ Analytics API (8086) → BigQuery [Read: dashboards, reports]
  └─→ API Gateway (8080) → Reactive Services → Cloud SQL [Write: create orders]
                              ↓
                         Saga Orchestration
                              ↓
                         CDC → BigQuery [Eventually consistent]
## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                          React UI                                │
│  ┌──────────────────────┐    ┌──────────────────────────────┐  │
│  │  Analytics Client    │    │    Gateway Client            │  │
│  │  (BigQuery queries)  │    │  (Order creation & mgmt)     │  │
│  └──────────┬───────────┘    └──────────┬───────────────────┘  │
└─────────────┼────────────────────────────┼──────────────────────┘
              │                            │
              ▼                            ▼
    ┌─────────────────┐          ┌──────────────────┐
    │  Analytics API  │          │   API Gateway    │
    │   Port: 8086    │          │   Port: 8080     │
    └────────┬────────┘          └────────┬─────────┘
             │                            │
             ▼                            ▼
      ┌───────────┐              ┌────────────────┐
      │  BigQuery │              │ Reactive       │
      │ (Analytics)│              │ Services       │
      └───────────┘              │ (Operational)  │
                                 └────────────────┘
```

## What Was Created

### 1. Analytics API Service ✅

**Location:** `/services/analytics-api/`

**Purpose:** Provides BigQuery-based analytics endpoints for the UI dashboard.

**Endpoints:**
- `GET /api/v1/analytics/daily-revenue` - Daily revenue metrics
- `GET /api/v1/analytics/order-status` - Status distribution
- `GET /api/v1/analytics/top-customers` - Top customers by revenue
- `GET /api/v1/analytics/revenue-by-country` - Geographic revenue
- `GET /api/v1/analytics/realtime` - Real-time metrics
- `GET /api/v1/analytics/cohort` - Cohort analysis
- `GET /api/v1/data-quality/metrics` - Data quality metrics
- `GET /api/v1/data-quality/dbt-tests` - dbt test results
- `GET /api/v1/data-quality/freshness` - Data freshness status

**Tech Stack:**
- Spring Boot 3.2 + WebFlux (Reactive)
- Google Cloud BigQuery
- Micrometer (Metrics & Tracing)
- Prometheus integration

**Files:**
- `pom.xml` - Maven dependencies with BigQuery SDK
- `AnalyticsApiApplication.java` - Main application with CORS
- `BigQueryConfig.java` - BigQuery client configuration
- `AnalyticsResponse.java` - DTOs for all response types
- `BigQueryService.java` - Core BigQuery query execution
- `DataQualityService.java` - Data quality queries
- `AnalyticsController.java` - REST endpoints for analytics
- `DataQualityController.java` - REST endpoints for data quality
- `application.yml` - Configuration
- `Dockerfile` - Multi-stage build
- `README.md` - Complete documentation

### 2. Updated UI Service Layer ✅

**Changes to `/ui/src/services/api.js`:**

```javascript
// Two separate API clients
const ANALYTICS_API_URL = 'http://localhost:8086/api/v1';  // BigQuery analytics
const API_GATEWAY_URL = 'http://localhost:8080';           // Reactive services

const apiClient = axios.create({ baseURL: ANALYTICS_API_URL });
const gatewayClient = axios.create({ baseURL: API_GATEWAY_URL });

// Gateway client adds:
// - X-Correlation-Id for distributed tracing
// - X-Customer-Id for rate limiting
```

**Changes to `/ui/src/services/dataService.js`:**

```javascript
export const orderService = {
  // Analytics (from BigQuery)
  getOrders: async (page, size, filters) => apiClient.get('/orders'),
  getOrderById: async (orderId) => apiClient.get(`/orders/${orderId}`),
  
  // Operational (from Reactive Services via Gateway)
  createOrder: async (orderData) => gatewayClient.post('/api/v1/orders', orderData),
  getOrderByIdRealtime: async (orderId) => gatewayClient.get(`/api/v1/orders/${orderId}`),
  getCustomerOrdersRealtime: async (customerId) => gatewayClient.get(`/api/v1/orders/customer/${customerId}`),
};
```

### 3. Create Order Dialog ✅

**New Component:** `/ui/src/components/CreateOrderDialog.js`

**Features:**
- Multi-item order creation
- Dynamic item addition/removal
- Real-time total calculation
- Form validation
- Error handling

**Usage:**
```jsx
<CreateOrderDialog
  open={dialogOpen}
  onClose={() => setDialogOpen(false)}
  onSuccess={handleCreateOrder}
/>
```

### 4. Enhanced Orders Page ✅

**Updated:** `/ui/src/pages/Orders.js`

**New Features:**
- "Create Order" button in header
- Create order dialog integration
- Success/error notifications (Snackbar)
- React Query mutation for order creation
- Automatic list refresh after creation

### 5. API Gateway Routing ✅

**Updated:** `/services/api-gateway/src/main/resources/application.yml`

**Added route for Analytics API:**
```yaml
- id: analytics-api
  uri: http://analytics-api:8086
  predicates:
  - Path=/api/v1/analytics/**,/api/v1/data-quality/**
  filters:
  - name: CircuitBreaker
  - name: RequestRateLimiter
    args:
      redis-rate-limiter.replenishRate: 100
      redis-rate-limiter.burstCapacity: 200
```

### 6. Kubernetes Deployment ✅

**Created:** `/kubernetes/base/analytics-api.yaml`

**Includes:**
- Deployment with 2-10 replicas (HPA)
- ConfigMap for application config
- Secret for GCP credentials
- ClusterIP Service
- PodDisruptionBudget
- Prometheus scraping annotations

### 7. Environment Configuration ✅

**Created:** `/ui/.env.example`

```bash
# Analytics API (BigQuery)
REACT_APP_ANALYTICS_API_URL=http://localhost:8086/api/v1

# API Gateway (Reactive Services)
REACT_APP_API_GATEWAY_URL=http://localhost:8080
```

## Data Flow

### Analytics Dashboard (Read-only)

```
UI → Analytics API → BigQuery
     (Port 8086)
```

**Use Case:** View historical data, revenue reports, customer analytics

### Order Creation (Write path)

```
UI → API Gateway → Order Service → Pub/Sub → Saga Coordinator
     (Port 8080)      (Port 8081)
                         ↓
                    Cloud SQL
                         ↓
                    CDC (Debezium)
                         ↓
                    BigQuery (eventually)
```

**Use Case:** Create new orders with saga orchestration

## Testing

### Start Services Locally

```bash
# Terminal 1: Order Service
cd services/order-service
mvn spring-boot:run

# Terminal 2: Payment Service
cd services/payment-service
mvn spring-boot:run

# Terminal 3: Inventory Service
cd services/inventory-service
mvn spring-boot:run

# Terminal 4: Saga Coordinator
cd services/saga-coordinator
mvn spring-boot:run

# Terminal 5: API Gateway
cd services/api-gateway
mvn spring-boot:run

# Terminal 6: Analytics API
cd services/analytics-api
mvn spring-boot:run

# Terminal 7: UI
cd ui
npm start
```

### Test Order Creation

1. Open UI: http://localhost:3000
2. Navigate to "Orders" page
3. Click "Create Order" button
4. Fill in:
   - Customer ID: `cust-123`
   - Product ID: `prod-1`
   - Quantity: `2`
   - Price: `29.99`
5. Click "Create Order"
6. Watch saga flow in service logs:
   - Order Service: Order created
   - Saga Coordinator: Orchestrating
   - Inventory Service: Reserved
   - Payment Service: Processed
   - Shipping Service: Created
   - Order Service: Confirmed

### Test Analytics Dashboard

1. Ensure BigQuery has data (from CDC pipeline)
2. Navigate to "Dashboard" page
3. View:
   - Daily revenue charts
   - Order status distribution
   - Top customers
   - Revenue by country
   - Real-time metrics

## Environment Variables

### Analytics API

| Variable | Description | Default |
|----------|-------------|---------|
| `GCP_PROJECT_ID` | GCP Project ID | - |
| `BIGQUERY_DATASET` | BigQuery dataset | `order_analytics` |
| `SERVER_PORT` | Port | `8086` |

### UI

| Variable | Description | Default |
|----------|-------------|---------|
| `REACT_APP_ANALYTICS_API_URL` | Analytics API URL | `http://localhost:8086/api/v1` |
| `REACT_APP_API_GATEWAY_URL` | API Gateway URL | `http://localhost:8080` |

## Deployment

### Build Analytics API

```bash
cd services/analytics-api
mvn clean package
docker build -t analytics-api:latest .
```

### Deploy to Kubernetes

```bash
kubectl apply -f kubernetes/base/analytics-api.yaml
kubectl apply -f kubernetes/base/api-gateway.yaml  # Updated with analytics route
```

### Update Deploy Script

The `deploy-all.sh` script now includes analytics-api:

```bash
./kubernetes/deploy-all.sh dev
```

## API Gateway Routes Summary

| Path | Target Service | Port | Purpose |
|------|----------------|------|---------|
| `/api/v1/orders/**` | order-service | 8081 | Order management |
| `/api/v1/payments/**` | payment-service | 8082 | Payment processing |
| `/api/v1/inventory/**` | inventory-service | 8083 | Inventory management |
| `/api/v1/shipping/**` | shipping-service | 8084 | Shipping management |
| `/api/v1/analytics/**` | analytics-api | 8086 | Analytics queries |
| `/api/v1/data-quality/**` | analytics-api | 8086 | Data quality |

## Monitoring

### Metrics

**Analytics API metrics:**
- `bigquery_query_duration_seconds` - Query execution time
- `bigquery_query_total` - Total queries
- `http_server_requests_seconds` - HTTP metrics

**Access Prometheus:**
```bash
kubectl port-forward svc/prometheus 9090:9090 -n monitoring
# Visit: http://localhost:9090
```

### Tracing

**View order creation trace:**
1. Open Jaeger: http://localhost:16686
2. Search for service: `api-gateway`
3. Operation: `POST /api/v1/orders`
4. View complete saga flow across all services

## Next Steps

1. **Populate BigQuery** - Ensure CDC pipeline is running to populate BigQuery tables
2. **Add BigQuery Schema** - Create `orders_fact` table with proper schema
3. **Test End-to-End** - Create order → Wait for CDC → View in analytics
4. **Add More Analytics** - Product analytics, revenue forecasting, etc.
5. **Implement Caching** - Redis cache for frequently accessed analytics

## Benefits

✅ **Separation of Concerns** - Analytics (read) vs Operational (write)  
✅ **Optimized Performance** - BigQuery for analytics, Cloud SQL for operations  
✅ **Reactive Architecture** - Non-blocking I/O throughout  
✅ **Distributed Tracing** - Track requests across all services  
✅ **Rate Limiting** - Protect both APIs from overload  
✅ **Circuit Breakers** - Graceful degradation on failures  
✅ **Scalable** - Independent scaling of analytics and operational services  
