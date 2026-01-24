#!/bin/bash
set -e

# Deploy all microservices to Cloud Run
# Usage: ./deploy-cloud-run.sh [environment]

ENVIRONMENT=${1:-dev}
PROJECT_ID=${GCP_PROJECT_ID:-order-analytics-platform}
REGION=${GCP_REGION:-asia-south1}

echo "🚀 Deploying microservices to Cloud Run"
echo "Environment: $ENVIRONMENT"
echo "Project: $PROJECT_ID"
echo "Region: $REGION"
echo ""

# Services to deploy
SERVICES=(
  "order-service:8081"
  "payment-service:8082"
  "inventory-service:8083"
  "shipping-service:8084"
  "saga-coordinator:8085"
  "analytics-api:8086"
  "api-gateway:8080"
)

# Function to build and push image
build_and_push() {
  local service=$1
  local port=$2
  
  # Check if Dockerfile exists
  if [ ! -f "services/$service/Dockerfile" ]; then
    echo "⚠️  Skipping $service - Dockerfile not found"
    return 1
  fi
  
  echo "📦 Building $service..."
  
  # Build Maven project
  if [ -f "services/$service/pom.xml" ]; then
    cd services/$service
    mvn clean package -DskipTests
    cd ../..
  fi
  
  # Build and push Docker image
  echo "🐳 Building and pushing Docker image for $service..."
  docker build -t gcr.io/$PROJECT_ID/$service:latest services/$service
  docker push gcr.io/$PROJECT_ID/$service:latest
  
  echo "✅ $service image built and pushed"
  return 0
}

# Function to deploy to Cloud Run
deploy_service() {
  local service=$1
  local port=$2
  
  echo "🚢 Deploying $service to Cloud Run..."
  
  # Cloud SQL connection name
  local CLOUD_SQL_INSTANCE="order-analytics-platform:asia-south1:order-db-dev"
  
  # Common environment variables for services with database
  local ENV_VARS="ENVIRONMENT=$ENVIRONMENT,GCP_PROJECT_ID=$PROJECT_ID"
  
  # Add database config for services that need it
  if [[ "$service" != "api-gateway" && "$service" != "analytics-api" ]]; then
    ENV_VARS="$ENV_VARS,DB_HOST=10.173.0.3,DB_PORT=5432,DB_NAME=orders,DB_USER=postgres,DB_PASSWORD=postgres"
  fi
  
  # Deploy with VPC connector and Cloud SQL connection
  gcloud run deploy $service-$ENVIRONMENT \
    --image=gcr.io/$PROJECT_ID/$service:latest \
    --platform=managed \
    --region=$REGION \
    --allow-unauthenticated \
    --port=$port \
    --memory=512Mi \
    --cpu=1 \
    --min-instances=0 \
    --max-instances=10 \
    --timeout=300 \
    --set-env-vars="$ENV_VARS" \
    --vpc-connector=vpc-connector \
    --vpc-egress=private-ranges-only \
    --quiet
  
  # Get service URL
  SERVICE_URL=$(gcloud run services describe $service-$ENVIRONMENT \
    --platform=managed \
    --region=$REGION \
    --format='value(status.url)')
  
  echo "✅ $service deployed: $SERVICE_URL"
  echo ""
}

# Main deployment flow
echo "Starting deployment..."
echo ""

for service_config in "${SERVICES[@]}"; do
  IFS=':' read -r service port <<< "$service_config"
  
  if build_and_push "$service" "$port"; then
    deploy_service "$service" "$port"
  fi
done

echo "🎉 All services deployed successfully!"
echo ""
echo "Get service URLs:"
echo "gcloud run services list --platform=managed --region=$REGION"
