# Cloud Run Deployment Guide

## Overview

This guide covers deploying the Order Analytics Platform microservices to **Google Cloud Run**, a fully managed serverless container platform.

## Why Cloud Run?

- ✅ **No cluster management** - No nodes, no Kubernetes complexity
- ✅ **Auto-scaling to zero** - Pay only when processing requests
- ✅ **Built-in load balancing** - Automatic SSL certificates
- ✅ **Faster deployment** - No YAML manifests needed
- ✅ **Better logging** - Direct access to Cloud Logging
- ✅ **Cost-effective** - No idle cluster costs

## Prerequisites

- GCP project with billing enabled
- gcloud CLI authenticated
- Docker installed locally
- Services built and pushed to GCR

## Quick Deploy

### Deploy All Services

```bash
# Set environment variables
export PROJECT_ID="order-analytics-platform"
export REGION="asia-south1"

# Run deployment script
bash scripts/deploy-cloud-run.sh dev
```

### Deploy Individual Service

```bash
# Build and push image
cd services/order-service
mvn clean package -DskipTests
docker build -t gcr.io/$PROJECT_ID/order-service:latest .
docker push gcr.io/$PROJECT_ID/order-service:latest

# Deploy to Cloud Run
gcloud run deploy order-service-dev \
  --image=gcr.io/$PROJECT_ID/order-service:latest \
  --platform=managed \
  --region=$REGION \
  --allow-unauthenticated \
  --port=8081 \
  --memory=512Mi \
  --cpu=1 \
  --min-instances=0 \
  --max-instances=10 \
  --timeout=300 \
  --set-env-vars="ENVIRONMENT=dev,SPRING_DATASOURCE_URL=jdbc:postgresql://..." \
  --vpc-connector=cloudrun-connector
```

## Service Configuration

### Environment Variables

Each service requires specific environment variables:

**order-service:**
```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://CLOUD_SQL_CONNECTION/orders_db
SPRING_DATASOURCE_USERNAME=orders_user
SPRING_DATASOURCE_PASSWORD=<secret>
SPRING_KAFKA_BOOTSTRAP_SERVERS=<kafka-host>:9092
REDIS_HOST=<redis-host>
ENVIRONMENT=dev
```

**payment-service:**
```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://CLOUD_SQL_CONNECTION/payments_db
SPRING_DATASOURCE_USERNAME=payments_user
SPRING_DATASOURCE_PASSWORD=<secret>
ENVIRONMENT=dev
```

**analytics-api:**
```bash
GCP_PROJECT_ID=order-analytics-platform
BIGQUERY_DATASET=order_analytics
BIGQUERY_ENABLED=false  # Set to true when BigQuery is configured
ENVIRONMENT=dev
```

### VPC Connector

To access Cloud SQL and other VPC resources:

```bash
# Create VPC connector
gcloud compute networks vpc-access connectors create cloudrun-connector \
  --region=$REGION \
  --subnet=default \
  --subnet-project=$PROJECT_ID

# Use in deployment
--vpc-connector=cloudrun-connector \
--vpc-egress=private-ranges-only
```

## Service URLs

After deployment, get service URLs:

```bash
# List all services
gcloud run services list --platform=managed --region=$REGION

# Get specific service URL
gcloud run services describe order-service-dev \
  --platform=managed \
  --region=$REGION \
  --format='value(status.url)'
```

## API Gateway Configuration

Update API Gateway to use Cloud Run service URLs:

```yaml
# application.yml
spring:
  cloud:
    gateway:
      routes:
      - id: order-service
        uri: https://order-service-dev-xxxxx-uc.a.run.app
        predicates:
        - Path=/api/v1/orders/**
```

## Monitoring

### View Logs

```bash
# View service logs
gcloud run services logs read order-service-dev \
  --platform=managed \
  --region=$REGION \
  --limit=100

# Tail logs in real-time
gcloud run services logs tail order-service-dev \
  --platform=managed \
  --region=$REGION
```

### Metrics

```bash
# Get service metrics
gcloud monitoring time-series list \
  --filter='metric.type="run.googleapis.com/request_count"' \
  --format=json
```

## Cost Optimization

### Scale to Zero

Cloud Run automatically scales to zero when not in use:

```bash
--min-instances=0  # Scale to zero when idle
--max-instances=10 # Limit max scaling
```

### Right-Size Resources

```bash
--memory=512Mi  # Minimum for Spring Boot apps
--cpu=1         # 1 vCPU
--timeout=300   # 5 minute timeout
```

### Request Limits

```bash
--concurrency=80  # Max concurrent requests per instance
```

## Troubleshooting

### Service Not Starting

Check logs:
```bash
gcloud run services logs read service-name --limit=50
```

Common issues:
- Port mismatch (ensure `--port` matches Spring Boot `server.port`)
- Missing environment variables
- Database connection issues

### Cold Start Performance

Optimize for faster cold starts:
- Use smaller base images (alpine)
- Minimize dependencies
- Set `--min-instances=1` for critical services

### Database Connection

Use Cloud SQL Proxy for Cloud SQL connections:

```bash
# In Cloud Run, use unix socket
SPRING_DATASOURCE_URL=jdbc:postgresql:///dbname?cloudSqlInstance=PROJECT:REGION:INSTANCE&socketFactory=com.google.cloud.sql.postgres.SocketFactory
```

## Migration from GKE

If migrating from GKE:

1. **Export configurations:**
   ```bash
   kubectl get configmap -n order-platform -o yaml > configs.yaml
   kubectl get secret -n order-platform -o yaml > secrets.yaml
   ```

2. **Update service discovery:**
   - Replace Kubernetes service DNS with Cloud Run URLs
   - Update API Gateway routes

3. **Update health checks:**
   - Cloud Run uses HTTP health checks on `/`
   - Ensure Spring Boot Actuator is accessible

4. **Test services individually:**
   ```bash
   curl https://service-url/actuator/health
   ```

5. **Update UI configuration:**
   ```bash
   # Update environment variables
   VITE_API_GATEWAY_URL=https://api-gateway-dev-xxxxx.a.run.app
   ```

## Production Considerations

### Security

- Enable authentication:
  ```bash
  --no-allow-unauthenticated
  ```
- Use Cloud IAM for service-to-service auth
- Store secrets in Secret Manager

### High Availability

- Deploy to multiple regions
- Use Cloud Load Balancer for multi-region routing
- Set `--min-instances=2` for critical services

### Performance

- Enable HTTP/2
- Use connection pooling for databases
- Implement caching with Cloud Memorystore

## Resources

- [Cloud Run Documentation](https://cloud.google.com/run/docs)
- [Spring Boot on Cloud Run](https://cloud.google.com/run/docs/quickstarts/build-and-deploy/deploy-java-service)
- [Cloud Run Pricing](https://cloud.google.com/run/pricing)
