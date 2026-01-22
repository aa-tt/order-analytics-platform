gcloud container clusters describe order-platform-dev --region asia-south1 --project order-analytics-platform --format="value(masterAuthorizedNetworksConfig.enabled)"

gcloud container clusters describe order-platform-dev --region asia-south1 --project order-analytics-platform --format="value(status,currentMasterVersion)"

gcloud container clusters update order-platform-dev --region asia-south1 --project order-analytics-platform --enable-master-authorized-networks --master-authorized-networks 136.226.244.187/32

---

## Next Steps for Deployment (Execute on Machine with Working Docker)

### 1. Clone Repository & Configure GKE Access
```bash
# Clone the repository
git clone <repo-url>
cd order-analytics-platform

# Get GKE credentials
gcloud container clusters get-credentials order-platform-dev --region asia-south1 --project order-analytics-platform

# Add your IP to authorized networks
YOUR_IP=$(curl -s ifconfig.me)
gcloud container clusters update order-platform-dev --region asia-south1 --project order-analytics-platform --enable-master-authorized-networks --master-authorized-networks $YOUR_IP/32

# Verify cluster access
kubectl get nodes
```

### 2. Build and Push UI Docker Image to GCR
```bash
cd ui-vite

# Configure Docker for GCR
gcloud auth configure-docker gcr.io

# Build UI image
docker build -t gcr.io/order-analytics-platform/ui:latest .

# Push to GCR
docker push gcr.io/order-analytics-platform/ui:latest
```

### 3. Deploy UI to Cloud Run via Terraform
```bash
cd ../terraform

# Update terraform.tfvars with the built image
cat > terraform/environments/dev/terraform.tfvars << EOF
ui_image = "gcr.io/order-analytics-platform/ui:latest"
analytics_api_url = "http://ANALYTICS_API_EXTERNAL_IP:8086/api/v1"
api_gateway_url = "http://API_GATEWAY_EXTERNAL_IP:8080"
EOF

# Apply Terraform to create Cloud Run service
terraform init
terraform plan -out=tfplan
terraform apply tfplan

# Note the Cloud Run URL from output
```

### 4. Build and Push Microservice Images
```bash
cd ../services

# Build all service images
for service in order-service payment-service inventory-service shipping-service saga-coordinator analytics-api api-gateway; do
  echo "Building $service..."
  docker build -t gcr.io/order-analytics-platform/$service:latest ./$service/
  docker push gcr.io/order-analytics-platform/$service:latest
done
```

### 5. Update Kubernetes Manifests with GCR Images
```bash
cd ../kubernetes/base

# Update image references in all YAML files
for file in *.yaml; do
  sed -i '' 's|image: .*order-service.*|image: gcr.io/order-analytics-platform/order-service:latest|g' $file
  sed -i '' 's|image: .*payment-service.*|image: gcr.io/order-analytics-platform/payment-service:latest|g' $file
  sed -i '' 's|image: .*inventory-service.*|image: gcr.io/order-analytics-platform/inventory-service:latest|g' $file
  sed -i '' 's|image: .*shipping-service.*|image: gcr.io/order-analytics-platform/shipping-service:latest|g' $file
  sed -i '' 's|image: .*saga-coordinator.*|image: gcr.io/order-analytics-platform/saga-coordinator:latest|g' $file
  sed -i '' 's|image: .*analytics-api.*|image: gcr.io/order-analytics-platform/analytics-api:latest|g' $file
  sed -i '' 's|image: .*api-gateway.*|image: gcr.io/order-analytics-platform/api-gateway:latest|g' $file
done
```

### 6. Deploy Services to GKE
```bash
# Create namespace
kubectl create namespace order-platform || true

# Deploy infrastructure (Kafka, monitoring)
kubectl apply -f kubernetes/base/kafka-infrastructure.yaml
kubectl apply -f kubernetes/base/monitoring.yaml

# Wait for Kafka to be ready
kubectl wait --for=condition=ready pod -l app=kafka -n order-platform --timeout=300s

# Deploy microservices
kubectl apply -f kubernetes/base/order-service.yaml
kubectl apply -f kubernetes/base/payment-service.yaml
kubectl apply -f kubernetes/base/inventory-service.yaml
kubectl apply -f kubernetes/base/shipping-service.yaml
kubectl apply -f kubernetes/base/saga-coordinator.yaml
kubectl apply -f kubernetes/base/analytics-api.yaml
kubectl apply -f kubernetes/base/api-gateway.yaml

# Check deployment status
kubectl get pods -n order-platform
kubectl get svc -n order-platform
```

### 7. Get Service Endpoints
```bash
# Get API Gateway external IP
kubectl get svc api-gateway -n order-platform -o jsonpath='{.status.loadBalancer.ingress[0].ip}'

# Get Analytics API external IP
kubectl get svc analytics-api -n order-platform -o jsonpath='{.status.loadBalancer.ingress[0].ip}'

# Update Cloud Run UI environment variables with these IPs
gcloud run services update ui-dev --region asia-south1 \
  --update-env-vars VITE_API_GATEWAY_URL=http://<API_GATEWAY_IP>:8080,VITE_ANALYTICS_API_URL=http://<ANALYTICS_API_IP>:8086/api/v1
```

### 8. Test End-to-End Flow
```bash
# Get Cloud Run UI URL
CLOUD_RUN_URL=$(gcloud run services describe ui-dev --region asia-south1 --format='value(status.url)')
echo "UI URL: $CLOUD_RUN_URL"

# Open in browser
open $CLOUD_RUN_URL

# Test order creation
API_GATEWAY_IP=$(kubectl get svc api-gateway -n order-platform -o jsonpath='{.status.loadBalancer.ingress[0].ip}')
curl -X POST http://$API_GATEWAY_IP:8080/api/v1/orders \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": "customer-123",
    "items": [{"productId": "product-1", "quantity": 2, "price": 99.99}],
    "totalAmount": 199.98
  }'

# Check BigQuery for analytics data
bq query --use_legacy_sql=false 'SELECT * FROM `order-analytics-platform.prod_dev.orders` LIMIT 10'
```

### 9. Monitor Deployments
```bash
# View logs
kubectl logs -f deployment/order-service -n order-platform
kubectl logs -f deployment/api-gateway -n order-platform

# Check Prometheus metrics
kubectl port-forward svc/prometheus -n order-platform 9090:9090

# Check Grafana dashboards
kubectl port-forward svc/grafana -n order-platform 3000:3000
```

### Notes:
- **GKE Cluster**: `order-platform-dev` in `asia-south1`
- **Cloud SQL**: `order-db-dev` connection available
- **BigQuery Datasets**: `raw_dev`, `staging_dev`, `prod_dev`
- **GCS Buckets**: `data-lake-dev`, `airflow-logs-dev`, `dbt-artifacts-dev`
- **Composer Airflow**: Available for orchestration

### Troubleshooting:
```bash
# If pods are not starting
kubectl describe pod <pod-name> -n order-platform

# Check events
kubectl get events -n order-platform --sort-by='.lastTimestamp'

# Restart a deployment
kubectl rollout restart deployment/<service-name> -n order-platform

# Scale manually
kubectl scale deployment/<service-name> --replicas=3 -n order-platform
```

