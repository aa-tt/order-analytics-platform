# Inventory Service (Python)

FastAPI-based inventory management service with PostgreSQL backend.

## Features

- **Reserve Inventory**: Reserve products for orders
- **Release Inventory**: Compensation action for cancelled orders
- **Health Check**: Database connectivity verification
- **PubSub Events**: Publishes inventory events for saga orchestration

## API Endpoints

- `POST /api/inventory/reserve` - Reserve inventory
- `POST /api/inventory/release` - Release reservation (compensation)
- `GET /health` - Health check
- `GET /` - Service info

## Local Testing

```bash
# Install dependencies
pip install -r requirements.txt

# Set environment variables
export DB_HOST=34.47.188.178
export DB_PORT=5432
export DB_NAME=orders
export DB_USER=postgres
export DB_PASSWORD=postgres
export GCP_PROJECT_ID=order-analytics-platform

# Run locally
uvicorn main:app --reload --port 8080
```

## Deployment

```bash
# Deploy to Cloud Run
gcloud run deploy inventory-service-dev \
  --source . \
  --region asia-south1 \
  --allow-unauthenticated \
  --set-env-vars="DB_HOST=34.47.188.178,DB_PORT=5432,DB_NAME=orders,DB_USER=postgres,DB_PASSWORD=postgres,GCP_PROJECT_ID=order-analytics-platform" \
  --min-instances=0 \
  --max-instances=10 \
  --memory=512Mi
```

## Request Examples

### Reserve Inventory

```bash
curl -X POST http://localhost:8080/api/inventory/reserve \
  -H "Content-Type: application/json" \
  -d '{
    "orderId": "ORD-123",
    "productId": "PROD-001",
    "quantity": 2,
    "correlationId": "corr-456"
  }'
```

### Release Inventory

```bash
curl -X POST http://localhost:8080/api/inventory/release \
  -H "Content-Type: application/json" \
  -d '{
    "orderId": "ORD-123",
    "reservationId": 1
  }'
```

## Advantages over Java Version

- **Simpler**: 250 lines vs 500+ lines (Java)
- **Faster cold start**: 0.5-1s vs 2-4s (JVM)
- **Smaller image**: 100MB vs 300MB
- **No R2DBC issues**: asyncpg connects reliably
- **Easier debugging**: Simple async/await vs Reactor stack traces
