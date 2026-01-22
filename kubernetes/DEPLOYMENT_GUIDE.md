# Kubernetes Deployment Guide

Complete Kubernetes manifests for the Order Analytics Platform microservices with observability infrastructure.

## 📁 Structure

```
kubernetes/
├── base/
│   ├── api-gateway.yaml       # API Gateway + Redis
│   ├── order-service.yaml     # Order Service + Cloud SQL Proxy
│   ├── saga-coordinator.yaml  # Saga Coordinator
│   ├── shipping-service.yaml  # Shipping Service
│   ├── payment-service.yaml   # Payment Service (existing)
│   └── inventory-service.yaml # Inventory Service (existing)
└── monitoring/
    └── observability.yaml     # Prometheus, Grafana, Jaeger
```

## 🚀 Quick Deployment

### 1. Prerequisites

```bash
# Set GCP project
export PROJECT_ID="your-gcp-project-id"
gcloud config set project $PROJECT_ID

# Create GKE cluster
gcloud container clusters create order-platform \
  --zone us-central1-a \
  --num-nodes 3 \
  --machine-type n1-standard-4 \
  --enable-autoscaling --min-nodes 3 --max-nodes 10 \
  --enable-stackdriver-kubernetes

# Get credentials
gcloud container clusters get-credentials order-platform --zone us-central1-a
```

### 2. Create Namespaces

```bash
kubectl apply -f - <<EOF
apiVersion: v1
kind: Namespace
metadata:
  name: order-platform
---
apiVersion: v1
kind: Namespace
metadata:
  name: monitoring
EOF
```

### 3. Create Service Account

```bash
# Create GCP service account
gcloud iam service-accounts create gke-workload-sa \
  --display-name="GKE Workload Identity Service Account"

# Grant permissions
gcloud projects add-iam-policy-binding $PROJECT_ID \
  --member="serviceAccount:gke-workload-sa@$PROJECT_ID.iam.gserviceaccount.com" \
  --role="roles/pubsub.publisher"

gcloud projects add-iam-policy-binding $PROJECT_ID \
  --member="serviceAccount:gke-workload-sa@$PROJECT_ID.iam.gserviceaccount.com" \
  --role="roles/pubsub.subscriber"

gcloud projects add-iam-policy-binding $PROJECT_ID \
  --member="serviceAccount:gke-workload-sa@$PROJECT_ID.iam.gserviceaccount.com" \
  --role="roles/cloudsql.client"

# Create Kubernetes service account
kubectl create serviceaccount gke-workload-sa -n order-platform

# Bind workload identity
gcloud iam service-accounts add-iam-policy-binding \
  gke-workload-sa@$PROJECT_ID.iam.gserviceaccount.com \
  --role roles/iam.workloadIdentityUser \
  --member "serviceAccount:$PROJECT_ID.svc.id.goog[order-platform/gke-workload-sa]"

kubectl annotate serviceaccount gke-workload-sa \
  -n order-platform \
  iam.gke.io/gcp-service-account=gke-workload-sa@$PROJECT_ID.iam.gserviceaccount.com
```

### 4. Update Secrets

Before deploying, update the secrets in each manifest:

```bash
# Update order-service.yaml
# Replace: db-password, gcp-credentials, project_id

# Update saga-coordinator.yaml
# Replace: gcp-credentials, project_id

# Update shipping-service.yaml
# Replace: db-password, gcp-credentials, project_id

# Update api-gateway.yaml
# Already configured with service discovery
```

### 5. Deploy Observability Stack

```bash
kubectl apply -f kubernetes/monitoring/observability.yaml

# Wait for pods to be ready
kubectl wait --for=condition=ready pod -l app=prometheus -n monitoring --timeout=120s
kubectl wait --for=condition=ready pod -l app=grafana -n monitoring --timeout=120s
kubectl wait --for=condition=ready pod -l app=jaeger -n monitoring --timeout=120s

# Get LoadBalancer IPs
kubectl get svc -n monitoring
```

**Access URLs:**
- Prometheus: `http://<prometheus-lb-ip>:9090`
- Grafana: `http://<grafana-lb-ip>:3000` (admin/admin123)
- Jaeger: `http://<jaeger-lb-ip>:16686`

### 6. Deploy Core Services

```bash
# Deploy in order
kubectl apply -f kubernetes/base/order-service.yaml
kubectl apply -f kubernetes/base/saga-coordinator.yaml
kubectl apply -f kubernetes/base/shipping-service.yaml
kubectl apply -f kubernetes/base/payment-service.yaml
kubectl apply -f kubernetes/base/inventory-service.yaml
kubectl apply -f kubernetes/base/api-gateway.yaml

# Verify deployments
kubectl get deployments -n order-platform
kubectl get pods -n order-platform -w
```

### 7. Verify Health

```bash
# Check all pods are running
kubectl get pods -n order-platform

# Check services
kubectl get svc -n order-platform

# Get API Gateway LoadBalancer IP
export API_GATEWAY_IP=$(kubectl get svc api-gateway -n order-platform -o jsonpath='{.status.loadBalancer.ingress[0].ip}')
echo "API Gateway: http://$API_GATEWAY_IP"

# Health checks
curl http://$API_GATEWAY_IP/orders/actuator/health
curl http://$API_GATEWAY_IP/payments/actuator/health
curl http://$API_GATEWAY_IP/inventory/actuator/health
curl http://$API_GATEWAY_IP/shipping/actuator/health
```

## 📊 Observability

### Prometheus Metrics

**Key metrics to monitor:**

```promql
# Request rate per service
rate(http_server_requests_seconds_count{job="order-service"}[5m])

# P95 latency
histogram_quantile(0.95, rate(http_server_requests_seconds_bucket[5m]))

# Error rate
rate(http_server_requests_seconds_count{status=~"5.."}[5m])

# Circuit breaker state
resilience4j_circuitbreaker_state

# Saga success rate
rate(saga_completed_total[5m]) / rate(saga_started_total[5m])
```

### Grafana Dashboards

Import pre-built dashboards:
1. Spring Boot 2.1 System Monitor (ID: 11378)
2. JVM Micrometer (ID: 4701)
3. Kubernetes Cluster Monitoring (ID: 7249)

### Jaeger Tracing

Track saga flows across services:
1. Search for `operation:POST /orders`
2. Expand trace to see all service calls
3. Identify bottlenecks and failures

## 🔍 Testing

### Create Order (End-to-End Saga)

```bash
curl -X POST http://$API_GATEWAY_IP/orders \
  -H "Content-Type: application/json" \
  -H "X-Customer-Id: cust-123" \
  -d '{
    "customerId": "cust-123",
    "items": [
      {"productId": "prod-1", "quantity": 2, "price": 29.99},
      {"productId": "prod-2", "quantity": 1, "price": 49.99}
    ],
    "totalAmount": 109.97
  }'
```

### Monitor Saga Flow

```bash
# Watch order-service logs
kubectl logs -f -l app=order-service -n order-platform

# Watch saga-coordinator logs
kubectl logs -f -l app=saga-coordinator -n order-platform

# Check Pub/Sub subscriptions
gcloud pubsub subscriptions list
```

### Test Rate Limiting

```bash
# Exceed rate limit (50 req/min for order-service)
for i in {1..60}; do
  curl -X GET http://$API_GATEWAY_IP/orders/$i
done

# Should see 429 Too Many Requests after ~50 requests
```

### Test Circuit Breaker

```bash
# Inject failures (configure in service)
# Circuit will open after 50% failure rate over 10 requests

# Test fallback
curl http://$API_GATEWAY_IP/orders/1
# Should return fallback response when circuit is open
```

## 🔧 Troubleshooting

### Pods not starting

```bash
# Check pod status
kubectl describe pod <pod-name> -n order-platform

# Check logs
kubectl logs <pod-name> -n order-platform

# Check events
kubectl get events -n order-platform --sort-by='.lastTimestamp'
```

### Cloud SQL Connection Issues

```bash
# Check Cloud SQL Proxy logs
kubectl logs <pod-name> -c cloud-sql-proxy -n order-platform

# Verify Cloud SQL instance
gcloud sql instances list

# Check IAM permissions
gcloud projects get-iam-policy $PROJECT_ID \
  --flatten="bindings[].members" \
  --filter="bindings.members:serviceAccount:gke-workload-sa@*"
```

### Pub/Sub Issues

```bash
# List topics
gcloud pubsub topics list

# List subscriptions
gcloud pubsub subscriptions list

# Check subscription details
gcloud pubsub subscriptions describe order-events-saga-sub

# Pull messages manually
gcloud pubsub subscriptions pull order-events-saga-sub --limit=5
```

### Observability Not Working

```bash
# Check Prometheus targets
kubectl port-forward svc/prometheus 9090:9090 -n monitoring
# Visit: http://localhost:9090/targets

# Check Grafana datasource
kubectl port-forward svc/grafana 3000:3000 -n monitoring
# Visit: http://localhost:3000

# Check Jaeger traces
kubectl port-forward svc/jaeger 16686:16686 -n monitoring
# Visit: http://localhost:16686
```

## 📈 Scaling

### Manual Scaling

```bash
# Scale order-service
kubectl scale deployment order-service --replicas=5 -n order-platform

# Scale saga-coordinator
kubectl scale deployment saga-coordinator --replicas=3 -n order-platform
```

### HPA (Horizontal Pod Autoscaler)

All services have HPA configured:

```bash
# Check HPA status
kubectl get hpa -n order-platform

# Describe HPA
kubectl describe hpa order-service-hpa -n order-platform

# HPA will auto-scale based on:
# - CPU > 70%
# - Memory > 80%
# - Custom metrics (request count for order-service)
```

### VPA (Vertical Pod Autoscaler)

```bash
# Install VPA (if not installed)
git clone https://github.com/kubernetes/autoscaler.git
cd autoscaler/vertical-pod-autoscaler
./hack/vpa-up.sh

# Apply VPA
kubectl apply -f - <<EOF
apiVersion: autoscaling.k8s.io/v1
kind: VerticalPodAutoscaler
metadata:
  name: order-service-vpa
  namespace: order-platform
spec:
  targetRef:
    apiVersion: apps/v1
    kind: Deployment
    name: order-service
  updatePolicy:
    updateMode: "Auto"
EOF
```

## 🔐 Security

### Network Policies

```bash
kubectl apply -f - <<EOF
apiVersion: networking.k8s.io/v1
kind: NetworkPolicy
metadata:
  name: order-service-policy
  namespace: order-platform
spec:
  podSelector:
    matchLabels:
      app: order-service
  policyTypes:
  - Ingress
  - Egress
  ingress:
  - from:
    - podSelector:
        matchLabels:
          app: api-gateway
    ports:
    - protocol: TCP
      port: 8081
  egress:
  - to:
    - podSelector:
        matchLabels:
          app: cloud-sql-proxy
    ports:
    - protocol: TCP
      port: 5432
EOF
```

### Pod Security Standards

```bash
# Label namespace with security standard
kubectl label namespace order-platform pod-security.kubernetes.io/enforce=restricted
```

## 🧹 Cleanup

```bash
# Delete all resources
kubectl delete -f kubernetes/base/
kubectl delete -f kubernetes/monitoring/

# Delete namespaces
kubectl delete namespace order-platform
kubectl delete namespace monitoring

# Delete GKE cluster
gcloud container clusters delete order-platform --zone us-central1-a

# Delete service accounts
gcloud iam service-accounts delete gke-workload-sa@$PROJECT_ID.iam.gserviceaccount.com
```

## 📚 Architecture Overview

```
                                    ┌─────────────────┐
                                    │   Prometheus    │
                                    │   (Metrics)     │
                                    └────────┬────────┘
                                             │
┌──────────┐      ┌─────────────┐          │          ┌─────────────┐
│  Client  │─────▶│ API Gateway │──────────┼─────────▶│   Grafana   │
└──────────┘      │  + Redis    │          │          │ (Dashboard) │
                  └──────┬──────┘          │          └─────────────┘
                         │                 │
         ┌───────────────┼─────────────────┼───────────┐
         │               │                 │           │
    ┌────▼────┐    ┌─────▼──────┐    ┌────▼────┐ ┌───▼──────┐
    │ Order   │    │  Payment   │    │Inventory│ │ Shipping │
    │ Service │    │  Service   │    │ Service │ │ Service  │
    └────┬────┘    └─────┬──────┘    └────┬────┘ └────┬─────┘
         │               │                 │           │
         └───────────────┼─────────────────┼───────────┘
                         │                 │
                    ┌────▼─────────────────▼────┐
                    │   Saga Coordinator        │
                    │   (Event Orchestration)   │
                    └──────────┬────────────────┘
                               │
                          ┌────▼────┐
                          │ Pub/Sub │
                          │ Events  │
                          └─────────┘

                    Distributed Tracing: Jaeger
```

## 🎯 Key Features

✅ **API Gateway**: Spring Cloud Gateway with rate limiting and circuit breaker  
✅ **Saga Pattern**: Choreography-based distributed transactions  
✅ **Event-Driven**: GCP Pub/Sub for async communication  
✅ **Observability**: Prometheus + Grafana + Jaeger  
✅ **Auto-Scaling**: HPA based on CPU, memory, and custom metrics  
✅ **High Availability**: Multi-replica deployments with PDB  
✅ **Cloud-Native**: Workload Identity, Cloud SQL Proxy  
✅ **Resilience**: Circuit breaker, retry, rate limiting  
✅ **Reactive**: WebFlux + R2DBC for non-blocking I/O  
