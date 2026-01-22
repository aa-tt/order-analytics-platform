#!/bin/bash
set -e

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

echo -e "${GREEN}================================================${NC}"
echo -e "${GREEN}   Order Analytics Platform - Quick Start${NC}"
echo -e "${GREEN}================================================${NC}"
echo ""

# Check prerequisites
echo -e "${YELLOW}🔍 Checking prerequisites...${NC}"

command -v terraform >/dev/null 2>&1 || { echo -e "${RED}❌ Terraform not found. Please install: https://www.terraform.io/downloads${NC}"; exit 1; }
command -v kubectl >/dev/null 2>&1 || { echo -e "${RED}❌ kubectl not found. Please install: https://kubernetes.io/docs/tasks/tools/${NC}"; exit 1; }
command -v gcloud >/dev/null 2>&1 || { echo -e "${RED}❌ gcloud CLI not found. Please install: https://cloud.google.com/sdk/docs/install${NC}"; exit 1; }
command -v node >/dev/null 2>&1 || { echo -e "${RED}❌ Node.js not found. Please install: https://nodejs.org/${NC}"; exit 1; }

echo -e "${GREEN}✅ All prerequisites found${NC}"
echo ""

# Get user input
read -p "Enter your GCP Project ID: " PROJECT_ID
read -p "Enter GCP Region [asia-south1]: " REGION
REGION=${REGION:-asia-south1}
read -p "Enter Environment (dev/staging/prod) [dev]: " ENV
ENV=${ENV:-dev}

echo ""
echo -e "${YELLOW}📝 Configuration:${NC}"
echo "  Project ID: $PROJECT_ID"
echo "  Region: $REGION"
echo "  Environment: $ENV"
echo ""

read -p "Continue with deployment? (y/n) " -n 1 -r
echo
if [[ ! $REPLY =~ ^[Yy]$ ]]
then
    echo "Deployment cancelled."
    exit 1
fi

# Export variables
export PROJECT_ID=$PROJECT_ID
export REGION=$REGION
export ENV=$ENV

# Update terraform.tfvars with user's project ID
echo -e "${YELLOW}📝 Updating Terraform configuration...${NC}"
sed -i '' "s/your-gcp-project-id/$PROJECT_ID/g" terraform/environments/$ENV/terraform.tfvars

# Authenticate with GCP
echo -e "${YELLOW}🔐 Authenticating with GCP...${NC}"
gcloud auth login
gcloud config set project $PROJECT_ID

# Enable required APIs
echo -e "${YELLOW}🔧 Enabling required GCP APIs...${NC}"
gcloud services enable \
  compute.googleapis.com \
  container.googleapis.com \
  bigquery.googleapis.com \
  composer.googleapis.com \
  pubsub.googleapis.com \
  storage-api.googleapis.com \
  dataflow.googleapis.com \
  sqladmin.googleapis.com

echo -e "${GREEN}✅ APIs enabled${NC}"

# Create GCS bucket for Terraform state
echo -e "${YELLOW}💾 Creating Terraform state bucket...${NC}"
gsutil mb -p $PROJECT_ID -l $REGION gs://${PROJECT_ID}-terraform-state 2>/dev/null || echo "Bucket already exists"

# Initialize and deploy infrastructure
echo -e "${YELLOW}🏗️  Deploying infrastructure with Terraform...${NC}"
echo "This may take 15-20 minutes..."

make terraform-init
make terraform-apply ENV=$ENV PROJECT_ID=$PROJECT_ID REGION=$REGION

echo -e "${GREEN}✅ Infrastructure deployed${NC}"

# Deploy Kubernetes resources
echo -e "${YELLOW}☸️  Deploying Kubernetes resources...${NC}"
make k8s-deploy ENV=$ENV PROJECT_ID=$PROJECT_ID REGION=$REGION

# Setup dbt
echo -e "${YELLOW}🎯 Setting up dbt...${NC}"
make dbt-init
make dbt-run ENV=$ENV

# Deploy Airflow DAGs
echo -e "${YELLOW}🌊 Deploying Airflow DAGs...${NC}"
make airflow-deploy ENV=$ENV PROJECT_ID=$PROJECT_ID REGION=$REGION

# Setup React UI
echo -e "${YELLOW}🌐 Setting up React UI...${NC}"
cd ui
cat > .env.local <<EOF
REACT_APP_API_URL=http://localhost:8080
REACT_APP_BIGQUERY_PROJECT=$PROJECT_ID
REACT_APP_ENV=$ENV
EOF
npm install
cd ..

echo ""
echo -e "${GREEN}================================================${NC}"
echo -e "${GREEN}   🎉 Deployment Complete!${NC}"
echo -e "${GREEN}================================================${NC}"
echo ""
echo -e "${YELLOW}📊 Access your resources:${NC}"
echo ""
echo "  1. GKE Cluster:"
echo "     gcloud container clusters get-credentials order-platform-$ENV --region=$REGION"
echo ""
echo "  2. BigQuery Console:"
echo "     https://console.cloud.google.com/bigquery?project=$PROJECT_ID"
echo ""
echo "  3. Cloud Composer (Airflow):"
echo "     https://console.cloud.google.com/composer?project=$PROJECT_ID"
echo ""
echo "  4. React UI (run locally):"
echo "     cd ui && npm start"
echo "     Open: http://localhost:3000"
echo ""
echo -e "${YELLOW}🔧 Useful commands:${NC}"
echo ""
echo "  Check Kubernetes status:  make k8s-status ENV=$ENV"
echo "  Run dbt models:          make dbt-run ENV=$ENV"
echo "  Trigger Airflow DAG:     make airflow-trigger ENV=$ENV"
echo "  View logs:               make k8s-logs ENV=$ENV"
echo "  Clean up:                make terraform-destroy ENV=$ENV"
echo ""
echo -e "${GREEN}Happy data engineering! 🚀${NC}"
