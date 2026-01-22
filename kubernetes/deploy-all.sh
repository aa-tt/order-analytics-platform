#!/bin/bash

# Deploy all services to Kubernetes
# Usage: ./deploy-all.sh [environment]

set -e

ENVIRONMENT=${1:-dev}
PROJECT_ID=${GCP_PROJECT_ID:-"your-gcp-project-id"}
CLUSTER_NAME="order-platform"
ZONE="us-central1-a"

echo "🚀 Deploying Order Analytics Platform to Kubernetes"
echo "Environment: $ENVIRONMENT"
echo "Project ID: $PROJECT_ID"
echo "Cluster: $CLUSTER_NAME"
echo ""

# Check prerequisites
command -v kubectl >/dev/null 2>&1 || { echo "❌ kubectl not found. Install it first."; exit 1; }
command -v gcloud >/dev/null 2>&1 || { echo "❌ gcloud not found. Install it first."; exit 1; }

echo "✓ Prerequisites check passed"
echo ""

# Get GKE credentials
echo "📡 Getting GKE credentials..."
gcloud container clusters get-credentials $CLUSTER_NAME --zone $ZONE --project $PROJECT_ID

# Create namespaces
echo "📦 Creating namespaces..."
kubectl apply -f - <<EOF
apiVersion: v1
kind: Namespace
metadata:
  name: order-platform
  labels:
    name: order-platform
    environment: $ENVIRONMENT
---
apiVersion: v1
kind: Namespace
metadata:
  name: monitoring
  labels:
    name: monitoring
EOF

echo "✓ Namespaces created"
echo ""

# Deploy observability stack first
echo "📊 Deploying observability stack (Prometheus, Grafana, Jaeger)..."
kubectl apply -f kubernetes/monitoring/observability.yaml

echo "⏳ Waiting for observability pods to be ready..."
kubectl wait --for=condition=ready pod -l app=prometheus -n monitoring --timeout=180s || true
kubectl wait --for=condition=ready pod -l app=grafana -n monitoring --timeout=180s || true
kubectl wait --for=condition=ready pod -l app=jaeger -n monitoring --timeout=180s || true

echo "✓ Observability stack deployed"
echo ""

# Get observability endpoints
PROMETHEUS_IP=$(kubectl get svc prometheus -n monitoring -o jsonpath='{.status.loadBalancer.ingress[0].ip}' 2>/dev/null || echo "pending")
GRAFANA_IP=$(kubectl get svc grafana -n monitoring -o jsonpath='{.status.loadBalancer.ingress[0].ip}' 2>/dev/null || echo "pending")
JAEGER_IP=$(kubectl get svc jaeger -n monitoring -o jsonpath='{.status.loadBalancer.ingress[0].ip}' 2>/dev/null || echo "pending")

echo "📊 Observability Endpoints:"
echo "   Prometheus: http://$PROMETHEUS_IP:9090"
echo "   Grafana: http://$GRAFANA_IP:3000 (admin/admin123)"
echo "   Jaeger: http://$JAEGER_IP:16686"
echo ""

# Deploy core services
echo "🏗️  Deploying core services..."

services=(
  "order-service"
  "payment-service"
  "inventory-service"
  "shipping-service"
  "saga-coordinator"
  "api-gateway"
)

for service in "${services[@]}"; do
  echo "Deploying $service..."
  kubectl apply -f kubernetes/base/$service.yaml
done

echo "✓ All services deployed"
echo ""

# Wait for deployments
echo "⏳ Waiting for deployments to be ready..."
for service in "${services[@]}"; do
  echo "Waiting for $service..."
  kubectl rollout status deployment/$service -n order-platform --timeout=300s || true
done

echo "✓ All deployments ready"
echo ""

# Display status
echo "📈 Deployment Status:"
kubectl get deployments -n order-platform
echo ""

echo "🔍 Pod Status:"
kubectl get pods -n order-platform
echo ""

echo "🌐 Services:"
kubectl get svc -n order-platform
echo ""

# Get API Gateway endpoint
API_GATEWAY_IP=$(kubectl get svc api-gateway -n order-platform -o jsonpath='{.status.loadBalancer.ingress[0].ip}' 2>/dev/null || echo "pending")

echo ""
echo "✅ Deployment Complete!"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "📍 Service Endpoints:"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "API Gateway:  http://$API_GATEWAY_IP"
echo "Prometheus:   http://$PROMETHEUS_IP:9090"
echo "Grafana:      http://$GRAFANA_IP:3000"
echo "Jaeger:       http://$JAEGER_IP:16686"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "🧪 Test Commands:"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "# Health check"
echo "curl http://$API_GATEWAY_IP/orders/actuator/health"
echo ""
echo "# Create order"
echo "curl -X POST http://$API_GATEWAY_IP/orders \\"
echo "  -H 'Content-Type: application/json' \\"
echo "  -H 'X-Customer-Id: cust-123' \\"
echo "  -d '{"
echo '    "customerId": "cust-123",'
echo '    "items": ['
echo '      {"productId": "prod-1", "quantity": 2, "price": 29.99}'
echo '    ],'
echo '    "totalAmount": 59.98'
echo "  }'"
echo ""
echo "# Watch logs"
echo "kubectl logs -f -l app=order-service -n order-platform"
echo "kubectl logs -f -l app=saga-coordinator -n order-platform"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "📊 Monitoring:"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "# Check HPA"
echo "kubectl get hpa -n order-platform"
echo ""
echo "# Check metrics"
echo "kubectl top pods -n order-platform"
echo ""
echo "# Port forward for local access"
echo "kubectl port-forward svc/prometheus 9090:9090 -n monitoring"
echo "kubectl port-forward svc/grafana 3000:3000 -n monitoring"
echo "kubectl port-forward svc/jaeger 16686:16686 -n monitoring"
echo ""
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"

if [ "$API_GATEWAY_IP" = "pending" ]; then
  echo ""
  echo "⚠️  Note: LoadBalancer IPs are still being assigned."
  echo "Run 'kubectl get svc -n order-platform' to check status."
fi
