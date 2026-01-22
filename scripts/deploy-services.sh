#!/bin/bash
# Deploy all microservices to GKE cluster

set -e

PROJECT_ID="order-analytics-platform"
CLUSTER_NAME="order-platform-dev"
REGION="asia-south1"
NAMESPACE="order-platform"

echo "====================================="
echo "Deploying Order Analytics Platform"
echo "====================================="

# Get GKE credentials
echo "Getting GKE credentials..."
gcloud container clusters get-credentials ${CLUSTER_NAME} --region ${REGION} --project ${PROJECT_ID}

# Create namespace
echo "Creating namespace..."
kubectl apply -f kubernetes/base/namespace.yaml

# Setup Workload Identity binding
echo "Setting up Workload Identity..."
gcloud iam service-accounts add-iam-policy-binding \
    gke-workload@${PROJECT_ID}.iam.gserviceaccount.com \
    --role roles/iam.workloadIdentityUser \
    --member "serviceAccount:${PROJECT_ID}.svc.id.goog[${NAMESPACE}/gke-workload-sa]"

# Deploy services using Helm
echo "Deploying Payment Service..."
helm upgrade --install payment-service ./helm/payment-service \
    --namespace ${NAMESPACE} \
    --create-namespace \
    --wait

echo "Deploying Inventory Service..."
kubectl apply -f kubernetes/base/inventory-service.yaml -n ${NAMESPACE}

# Deploy Debezium CDC
echo "Deploying Debezium CDC connector..."
kubectl apply -f kubernetes/base/debezium-cdc.yaml -n ${NAMESPACE}

# Wait for deployments
echo "Waiting for deployments to be ready..."
kubectl rollout status deployment/payment-service -n ${NAMESPACE}
kubectl rollout status deployment/inventory-service -n ${NAMESPACE}
kubectl rollout status deployment/debezium-server -n ${NAMESPACE}

echo "====================================="
echo "Deployment complete!"
echo "====================================="

# Show service status
kubectl get pods -n ${NAMESPACE}
kubectl get svc -n ${NAMESPACE}

echo ""
echo "To forward ports for local testing:"
echo "kubectl port-forward -n ${NAMESPACE} svc/payment-service 8082:8082"
echo "kubectl port-forward -n ${NAMESPACE} svc/inventory-service 8083:8083"
