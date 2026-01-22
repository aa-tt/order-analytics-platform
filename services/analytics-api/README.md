# Analytics API Service

Spring Boot microservice that provides BigQuery-based analytics endpoints for the UI dashboard.

## Features

- **Daily Revenue Analytics** - Revenue, order count, and AOV by date
- **Order Status Distribution** - Real-time status breakdown
- **Top Customers** - Customer ranking by revenue and order frequency
- **Revenue by Country** - Geographic revenue distribution
- **Real-time Metrics** - Live order and revenue metrics
- **Cohort Analysis** - Customer retention and lifetime value
- **Data Quality Metrics** - Data validation and quality scores
- **Data Freshness** - Table lag monitoring

## Tech Stack

- Spring Boot 3.2 + WebFlux (Reactive)
- Google Cloud BigQuery
- Micrometer (Metrics & Tracing)
- Spring Actuator (Health checks)

## Endpoints

### Analytics

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/v1/analytics/daily-revenue` | GET | Daily revenue metrics |
| `/api/v1/analytics/order-status` | GET | Order status distribution |
| `/api/v1/analytics/top-customers` | GET | Top customers by revenue |
| `/api/v1/analytics/revenue-by-country` | GET | Revenue by country |
| `/api/v1/analytics/realtime` | GET | Real-time metrics |
| `/api/v1/analytics/cohort` | GET | Cohort analysis |

### Data Quality

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/v1/data-quality/metrics` | GET | Data quality metrics |
| `/api/v1/data-quality/dbt-tests` | GET | dbt test results |
| `/api/v1/data-quality/freshness` | GET | Data freshness status |

## Configuration

Create `application.yml`:

```yaml
gcp:
  project-id: your-gcp-project-id

bigquery:
  dataset: order_analytics
```

## Running Locally

```bash
# Build
mvn clean package

# Run
java -jar target/analytics-api-1.0.0.jar

# Or with Maven
mvn spring-boot:run
```

## Docker

```bash
# Build
docker build -t analytics-api:latest .

# Run
docker run -p 8086:8086 \
  -e GCP_PROJECT_ID=your-project \
  -e BIGQUERY_DATASET=order_analytics \
  analytics-api:latest
```

## Testing

```bash
# Health check
curl http://localhost:8086/actuator/health

# Daily revenue
curl "http://localhost:8086/api/v1/analytics/daily-revenue?startDate=2024-01-01&endDate=2024-01-31"

# Real-time metrics
curl http://localhost:8086/api/v1/analytics/realtime

# Top customers
curl "http://localhost:8086/api/v1/analytics/top-customers?limit=10"
```

## BigQuery Schema

The service expects the following BigQuery tables:

### `orders_fact` (Main fact table)

```sql
CREATE TABLE order_analytics.orders_fact (
  order_id STRING,
  customer_id STRING,
  customer_name STRING,
  total_amount NUMERIC,
  status STRING,
  payment_method STRING,
  shipping_country STRING,
  order_timestamp TIMESTAMP,
  updated_at TIMESTAMP,
  created_at TIMESTAMP
);
```

## Metrics

Prometheus metrics available at `/actuator/prometheus`:

- `bigquery_query_duration_seconds` - Query execution time
- `bigquery_query_total` - Total queries executed
- `http_server_requests_seconds` - HTTP request metrics

## Environment Variables

| Variable | Description | Default |
|----------|-------------|---------|
| `GCP_PROJECT_ID` | GCP Project ID | - |
| `BIGQUERY_DATASET` | BigQuery dataset name | `order_analytics` |
| `SERVER_PORT` | Server port | `8086` |
| `ENVIRONMENT` | Environment name | `dev` |

## Integration with UI

The UI connects to this service for all analytics queries:

```javascript
// ui/src/services/api.js
const ANALYTICS_API_URL = process.env.REACT_APP_ANALYTICS_API_URL || 'http://localhost:8086/api/v1';
```

## Architecture

```
UI Dashboard → API Gateway → Analytics API → BigQuery
                                 ↓
                            Prometheus Metrics
```

The Analytics API queries aggregated data from BigQuery, which is populated by:

```
Reactive Services → Cloud SQL → CDC (Debezium) → Pub/Sub → Dataflow → BigQuery
```

## Performance

- BigQuery queries are optimized with proper WHERE clauses and aggregations
- Reactive WebFlux for non-blocking I/O
- Query results are streamed for large datasets
- Connection pooling and query caching

## Monitoring

- Health endpoint: `/actuator/health`
- Metrics: `/actuator/prometheus`
- Info: `/actuator/info`

## License

MIT
