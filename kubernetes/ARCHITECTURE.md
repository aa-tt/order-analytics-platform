# Kubernetes and CDC Architecture

This document explains the Kubernetes deployment architecture and CDC (Change Data Capture) implementation for the Order Analytics Platform.

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────────────┐
│                              GKE Cluster                                 │
│  ┌───────────────────┐  ┌───────────────────┐  ┌──────────────────┐   │
│  │  Payment Service  │  │ Inventory Service │  │  Order Service   │   │
│  │  (Port 8082)      │  │  (Port 8083)      │  │  (Port 8081)     │   │
│  │                   │  │                   │  │                  │   │
│  │  ┌─────────────┐  │  │  ┌─────────────┐  │  │  ┌────────────┐  │   │
│  │  │ App         │  │  │  │ App         │  │  │  │ App        │  │   │
│  │  │ Container   │  │  │  │ Container   │  │  │  │ Container  │  │   │
│  │  └─────────────┘  │  │  └─────────────┘  │  │  └────────────┘  │   │
│  │  ┌─────────────┐  │  │  ┌─────────────┐  │  │  ┌────────────┐  │   │
│  │  │ Cloud SQL   │  │  │  │ Cloud SQL   │  │  │  │ Cloud SQL  │  │   │
│  │  │ Proxy       │  │  │  │ Proxy       │  │  │  │ Proxy      │  │   │
│  │  └─────────────┘  │  │  └─────────────┘  │  │  └────────────┘  │   │
│  └─────────┬─────────┘  └─────────┬─────────┘  └────────┬─────────┘   │
│            │                      │                      │             │
│            └──────────────────────┼──────────────────────┘             │
│                                   │                                    │
│  ┌────────────────────────────────┼─────────────────────────────────┐ │
│  │               Cloud SQL PostgreSQL (Private IP)                  │ │
│  │                                                                   │ │
│  │  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐          │ │
│  │  │   payments   │  │  inventory   │  │    orders    │          │ │
│  │  └──────────────┘  └──────────────┘  └──────────────┘          │ │
│  │                                                                   │ │
│  │  Logical Replication Slot (WAL)                                  │ │
│  │            │                                                      │ │
│  └────────────┼──────────────────────────────────────────────────────┘ │
│               │                                                        │
│  ┌────────────▼──────────────────┐                                    │
│  │    Debezium Server (CDC)      │                                    │
│  │    - Captures DB changes      │                                    │
│  │    - Publishes to Pub/Sub     │                                    │
│  └────────────┬──────────────────┘                                    │
└───────────────┼───────────────────────────────────────────────────────┘
                │
                ▼
        ┌───────────────┐
        │  Pub/Sub      │
        │  cdc-events   │
        └───────┬───────┘
                │
                ▼
        ┌───────────────────┐
        │  Dataflow         │
        │  CDC Pipeline     │
        │  - Parse events   │
        │  - Transform      │
        │  - Route by table │
        └─────────┬─────────┘
                  │
                  ▼
        ┌─────────────────────┐
        │    BigQuery         │
        │  Raw CDC Tables:    │
        │  - cdc_payments     │
        │  - cdc_inventory    │
        │  - cdc_orders       │
        └─────────────────────┘
```

## Components

### 1. Microservices on GKE

Each microservice runs as a Kubernetes Deployment with:

- **Application Container**: Spring Boot reactive service
- **Cloud SQL Proxy Sidecar**: Secure connection to Cloud SQL
- **Horizontal Pod Autoscaler**: Auto-scaling based on CPU/memory
- **Service Account**: Workload Identity for GCP authentication

**Configuration:**
- ConfigMaps for application settings
- Secrets for database credentials
- Resource requests/limits for optimal scheduling

### 2. Cloud SQL PostgreSQL

**Features:**
- Private IP connection via VPC peering
- Logical replication enabled for CDC
- Dedicated users per service for security
- Automated backups and point-in-time recovery

**Database Users:**
- `payment-service`: Write access to payments table
- `inventory-service`: Write access to inventory tables
- `order-service`: Write access to orders table
- `debezium`: Replication permissions for CDC

### 3. Debezium CDC Connector

**Purpose:** Capture all database changes in real-time

**How it works:**
1. Connects to PostgreSQL replication slot
2. Reads Write-Ahead Log (WAL) for changes
3. Transforms changes into Debezium events
4. Publishes to Google Pub/Sub

**Configuration:**
- Uses `pgoutput` plugin (native PostgreSQL)
- Monitors specific tables: payments, inventory, orders, shipments
- Maintains offset storage for restart capability
- Publishes to `cdc-events` topic

**Event Format:**
```json
{
  "source": {
    "table": "payments",
    "db": "orders"
  },
  "op": "c",  // c=create, u=update, d=delete
  "before": null,
  "after": {
    "id": 123,
    "order_id": "ORD-001",
    "amount": 99.99,
    "status": "COMPLETED"
  },
  "ts_ms": 1706000000000
}
```

### 4. Dataflow Streaming Pipeline

**Purpose:** Stream CDC events to BigQuery

**Process:**
1. Read from Pub/Sub `cdc-events` topic
2. Parse Debezium event format
3. Extract table name and operation type
4. Route to appropriate BigQuery table
5. Write with deduplication

**BigQuery Tables:**
- `raw_dev.cdc_payments` - Payment change history
- `raw_dev.cdc_inventory` - Inventory change history
- `raw_dev.cdc_orders` - Order change history

**Additional Fields:**
- `_cdc_operation`: Type of operation (c/u/d)
- `_cdc_timestamp`: When change occurred
- `_cdc_source_table`: Source table name

## Data Flow

### Application Events
```
Service → Application Logic → Pub/Sub (order-events/payment-events)
                                  ↓
                            BigQuery (via Dataflow)
```

### CDC Events
```
Service → PostgreSQL Write → WAL → Debezium → Pub/Sub (cdc-events)
                                                   ↓
                                         Dataflow CDC Pipeline
                                                   ↓
                                         BigQuery (cdc_* tables)
```

### Why Both Approaches?

1. **Application Events** (Pub/Sub direct):
   - Business events (order created, payment completed)
   - Enriched with business context
   - Real-time analytics and dashboards
   - Service-to-service communication

2. **CDC Events** (Database replication):
   - Complete audit trail of all changes
   - Captures updates from any source (admin tools, scripts)
   - Data warehouse integration
   - Historical analysis and compliance

## Deployment

### Prerequisites
```bash
# GKE cluster running
# Cloud SQL instance provisioned
# Pub/Sub topics created
```

### Step 1: Setup Database
```bash
./scripts/setup-database.sh
```

This will:
- Enable logical replication
- Create database schemas
- Create service users
- Setup CDC publication and replication slot

### Step 2: Deploy Services
```bash
./scripts/deploy-services.sh
```

This will:
- Create namespace and service accounts
- Deploy microservices with Cloud SQL proxy
- Deploy Debezium CDC connector
- Configure autoscaling

### Step 3: Deploy CDC Pipeline
```bash
cd dataflow
./deploy-cdc-pipeline.sh
```

This will:
- Start Dataflow streaming job
- Read from cdc-events topic
- Write to BigQuery tables

### Step 4: Verify Deployment
```bash
# Check pods
kubectl get pods -n order-platform

# Check services
kubectl get svc -n order-platform

# Check CDC events
gcloud pubsub subscriptions pull cdc-events-sub --limit=5

# Check BigQuery
bq query "SELECT COUNT(*) FROM raw_dev.cdc_payments"
```

## Monitoring

### Application Health
```bash
# Payment service
kubectl port-forward -n order-platform svc/payment-service 8082:8082
curl http://localhost:8082/actuator/health

# Inventory service
kubectl port-forward -n order-platform svc/inventory-service 8083:8083
curl http://localhost:8083/actuator/health
```

### CDC Status
```bash
# Check Debezium logs
kubectl logs -n order-platform deployment/debezium-server -f

# Check replication lag
./cloud-sql-proxy order-analytics-platform:asia-south1:order-db-dev &
psql -h 127.0.0.1 -U postgres -d orders \
  -c "SELECT * FROM pg_stat_replication;"
```

### Dataflow Pipeline
```bash
# View in console
https://console.cloud.google.com/dataflow

# Or use gcloud
gcloud dataflow jobs list --region=asia-south1
gcloud dataflow jobs show <JOB_ID> --region=asia-south1
```

## Scaling

### Application Scaling
Automatic via HPA based on:
- CPU utilization (70% target)
- Memory utilization (80% target)

Manual scaling:
```bash
kubectl scale deployment payment-service -n order-platform --replicas=5
```

### CDC Scaling
- Debezium: Single instance (stateful)
- Dataflow: Auto-scales based on backlog

## Troubleshooting

### Common Issues

**Issue: Services can't connect to database**
```bash
# Check Cloud SQL Proxy logs
kubectl logs -n order-platform <pod-name> -c cloud-sql-proxy

# Verify Workload Identity
gcloud iam service-accounts get-iam-policy \
  gke-workload@order-analytics-platform.iam.gserviceaccount.com
```

**Issue: CDC not capturing changes**
```bash
# Check replication slot
psql -c "SELECT * FROM pg_replication_slots WHERE slot_name='debezium_slot';"

# Check Debezium status
kubectl logs -n order-platform deployment/debezium-server | grep ERROR
```

**Issue: High latency in CDC pipeline**
```bash
# Check Pub/Sub backlog
gcloud pubsub subscriptions describe cdc-events-sub

# Check Dataflow worker count
gcloud dataflow jobs describe <JOB_ID> --region=asia-south1
```

## Security

### Network Security
- All database traffic via private IP (VPC peering)
- Cloud SQL Proxy for encrypted connections
- Network policies restrict pod-to-pod traffic

### Access Control
- Workload Identity for service authentication
- Separate database users per service with minimal permissions
- Secrets management via Kubernetes Secrets

### Data Protection
- Database encryption at rest (Cloud SQL automatic)
- TLS for all service-to-service communication
- Audit logging enabled for all database access

## Cost Optimization

### Compute
- Preemptible nodes for non-critical workloads
- Right-sized resource requests/limits
- HPA prevents over-provisioning

### Storage
- Cloud SQL: db-custom-1-3840 (right-sized)
- BigQuery: Partitioned tables by date
- Pub/Sub: Message retention 7 days

### Data Transfer
- Private IP for Cloud SQL (no egress charges)
- Regional resources (minimize cross-region)
- Streaming inserts to BigQuery (cost-effective)
