
.PHONY: help init terraform-init terraform-plan terraform-apply terraform-destroy \
        k8s-deploy k8s-delete dbt-init dbt-run dbt-test airflow-deploy ui-install \
        ui-dev ui-build docker-build docker-push all clean

# Variables
ENV ?= dev
PROJECT_ID ?= your-gcp-project-id
REGION ?= us-central1
CLUSTER_NAME = order-platform-$(ENV)

help:
	@echo "Order Analytics Platform - Makefile Commands"
	@echo "============================================="
	@echo ""
	@echo "Setup & Initialization:"
	@echo "  make init                - Initialize all components"
	@echo "  make terraform-init      - Initialize Terraform"
	@echo ""
	@echo "Infrastructure (Terraform):"
	@echo "  make terraform-plan      - Plan infrastructure changes"
	@echo "  make terraform-apply     - Deploy infrastructure"
	@echo "  make terraform-destroy   - Destroy infrastructure"
	@echo ""
	@echo "Kubernetes:"
	@echo "  make k8s-deploy         - Deploy Kubernetes resources"
	@echo "  make k8s-delete         - Delete Kubernetes resources"
	@echo "  make k8s-status         - Check pod status"
	@echo ""
	@echo "dbt:"
	@echo "  make dbt-init           - Setup dbt project"
	@echo "  make dbt-run            - Run dbt models"
	@echo "  make dbt-test           - Run dbt tests"
	@echo "  make dbt-docs           - Generate dbt documentation"
	@echo ""
	@echo "Airflow:"
	@echo "  make airflow-deploy     - Deploy Airflow DAGs"
	@echo "  make airflow-trigger    - Trigger DAG manually"
	@echo ""
	@echo "React UI:"
	@echo "  make ui-install         - Install UI dependencies"
	@echo "  make ui-dev             - Start development server"
	@echo "  make ui-build           - Build production bundle"
	@echo ""
	@echo "Docker:"
	@echo "  make docker-build       - Build all Docker images"
	@echo "  make docker-push        - Push images to registry"
	@echo ""
	@echo "Complete Deployment:"
	@echo "  make all ENV=dev        - Deploy everything (dev)"
	@echo "  make all ENV=prod       - Deploy everything (prod)"
	@echo ""
	@echo "Cleanup:"
	@echo "  make clean              - Clean temporary files"
	@echo ""
	@echo "Examples:"
	@echo "  make all ENV=dev PROJECT_ID=my-project"
	@echo "  make terraform-apply ENV=prod"
	@echo "  make k8s-deploy ENV=staging"

# ============================================
# Initialization
# ============================================

init: terraform-init dbt-init ui-install
	@echo "✅ All components initialized"

# ============================================
# Terraform Commands
# ============================================

terraform-init:
	@echo "🔧 Initializing Terraform..."
	cd terraform && terraform init

terraform-plan:
	@echo "📋 Planning Terraform changes for $(ENV)..."
	cd terraform && terraform plan \
		-var-file=environments/$(ENV)/terraform.tfvars \
		-var="project_id=$(PROJECT_ID)" \
		-var="region=$(REGION)" \
		-var="environment=$(ENV)"

terraform-apply:
	@echo "🚀 Applying Terraform changes for $(ENV)..."
	cd terraform && terraform apply \
		-var-file=environments/$(ENV)/terraform.tfvars \
		-var="project_id=$(PROJECT_ID)" \
		-var="region=$(REGION)" \
		-var="environment=$(ENV)" \
		-auto-approve

terraform-destroy:
	@echo "💥 Destroying infrastructure for $(ENV)..."
	@echo "⚠️  This will delete all resources. Press Ctrl+C to cancel..."
	@sleep 5
	cd terraform && terraform destroy \
		-var-file=environments/$(ENV)/terraform.tfvars \
		-var="project_id=$(PROJECT_ID)" \
		-var="region=$(REGION)" \
		-var="environment=$(ENV)" \
		-auto-approve

# ============================================
# Kubernetes Commands
# ============================================

k8s-get-credentials:
	@echo "🔑 Getting GKE credentials..."
	gcloud container clusters get-credentials $(CLUSTER_NAME) \
		--region=$(REGION) \
		--project=$(PROJECT_ID)

k8s-deploy: k8s-get-credentials
	@echo "☸️  Deploying Kubernetes resources for $(ENV)..."
	kubectl apply -k kubernetes/overlays/$(ENV)
	@echo "✅ Kubernetes deployment complete"

k8s-delete: k8s-get-credentials
	@echo "🗑️  Deleting Kubernetes resources for $(ENV)..."
	kubectl delete -k kubernetes/overlays/$(ENV)

k8s-status: k8s-get-credentials
	@echo "📊 Checking Kubernetes status..."
	kubectl get pods -n order-system
	kubectl get svc -n order-system
	kubectl get ingress -n order-system

k8s-logs: k8s-get-credentials
	@echo "📝 Fetching logs..."
	kubectl logs -n order-system -l app=order-service --tail=100

# ============================================
# dbt Commands
# ============================================

dbt-init:
	@echo "🎯 Setting up dbt project..."
	cd dbt && pip install dbt-bigquery>=1.7.0
	cd dbt && dbt deps

dbt-run:
	@echo "🔄 Running dbt models for $(ENV)..."
	cd dbt && dbt run --target=$(ENV) --profiles-dir=profiles

dbt-test:
	@echo "✅ Running dbt tests for $(ENV)..."
	cd dbt && dbt test --target=$(ENV) --profiles-dir=profiles

dbt-docs:
	@echo "📚 Generating dbt documentation..."
	cd dbt && dbt docs generate --target=$(ENV) --profiles-dir=profiles
	cd dbt && dbt docs serve --port=8080

dbt-debug:
	@echo "🔍 Debugging dbt configuration..."
	cd dbt && dbt debug --target=$(ENV) --profiles-dir=profiles

# ============================================
# Airflow Commands
# ============================================

airflow-deploy:
	@echo "🌊 Deploying Airflow DAGs to Cloud Composer..."
	gcloud composer environments storage dags import \
		--environment=order-pipeline-$(ENV) \
		--location=$(REGION) \
		--source=airflow/dags/ \
		--project=$(PROJECT_ID)
	@echo "✅ Airflow DAGs deployed"

airflow-trigger:
	@echo "▶️  Triggering DAG: daily_etl_pipeline..."
	gcloud composer environments run order-pipeline-$(ENV) \
		--location=$(REGION) \
		--project=$(PROJECT_ID) \
		dags trigger -- daily_etl_pipeline

airflow-list:
	@echo "📋 Listing Airflow DAGs..."
	gcloud composer environments run order-pipeline-$(ENV) \
		--location=$(REGION) \
		--project=$(PROJECT_ID) \
		dags list

# ============================================
# React UI Commands
# ============================================

ui-install:
	@echo "📦 Installing UI dependencies..."
	cd ui && npm install

ui-dev:
	@echo "🌐 Starting React development server..."
	cd ui && npm start

ui-build:
	@echo "🏗️  Building React production bundle..."
	cd ui && npm run build

ui-test:
	@echo "🧪 Running UI tests..."
	cd ui && npm test

ui-deploy:
	@echo "🚀 Deploying UI to GCS..."
	cd ui && npm run build
	gsutil -m rsync -r -d ui/build gs://$(PROJECT_ID)-ui-$(ENV)
	@echo "✅ UI deployed to: https://storage.googleapis.com/$(PROJECT_ID)-ui-$(ENV)/index.html"

# ============================================
# Docker Commands
# ============================================

docker-build:
	@echo "🐳 Building Docker images..."
	cd services/order-service && docker build -t gcr.io/$(PROJECT_ID)/order-service:$(ENV) .
	cd services/api-gateway && docker build -t gcr.io/$(PROJECT_ID)/api-gateway:$(ENV) .
	cd services/bigquery-sink && docker build -t gcr.io/$(PROJECT_ID)/bigquery-sink:$(ENV) .
	@echo "✅ Docker images built"

docker-push: docker-build
	@echo "📤 Pushing Docker images to GCR..."
	docker push gcr.io/$(PROJECT_ID)/order-service:$(ENV)
	docker push gcr.io/$(PROJECT_ID)/api-gateway:$(ENV)
	docker push gcr.io/$(PROJECT_ID)/bigquery-sink:$(ENV)
	@echo "✅ Docker images pushed"

# ============================================
# Complete Deployment
# ============================================

all: terraform-apply k8s-deploy dbt-run airflow-deploy ui-build
	@echo ""
	@echo "🎉 Complete deployment successful!"
	@echo ""
	@echo "📊 Access your resources:"
	@echo "  - GKE Cluster: $(CLUSTER_NAME)"
	@echo "  - BigQuery Console: https://console.cloud.google.com/bigquery?project=$(PROJECT_ID)"
	@echo "  - Cloud Composer: https://console.cloud.google.com/composer?project=$(PROJECT_ID)"
	@echo "  - React UI: http://localhost:3000 (run 'make ui-dev')"
	@echo ""
	@echo "🔗 Next steps:"
	@echo "  1. Verify Kubernetes pods: make k8s-status"
	@echo "  2. Check dbt models: make dbt-test"
	@echo "  3. Monitor Airflow DAGs: make airflow-list"
	@echo "  4. Start UI development: make ui-dev"
	@echo ""

# ============================================
# Cleanup
# ============================================

clean:
	@echo "🧹 Cleaning temporary files..."
	find . -type d -name "__pycache__" -exec rm -rf {} + 2>/dev/null || true
	find . -type d -name "node_modules" -exec rm -rf {} + 2>/dev/null || true
	find . -type d -name ".terraform" -exec rm -rf {} + 2>/dev/null || true
	find . -type f -name "*.pyc" -delete 2>/dev/null || true
	find . -type f -name ".DS_Store" -delete 2>/dev/null || true
	rm -rf dbt/target dbt/dbt_packages dbt/logs 2>/dev/null || true
	rm -rf ui/build 2>/dev/null || true
	@echo "✅ Cleanup complete"

# ============================================
# Utility Commands
# ============================================

check-env:
	@echo "🔍 Checking environment variables..."
	@echo "  PROJECT_ID: $(PROJECT_ID)"
	@echo "  REGION: $(REGION)"
	@echo "  ENV: $(ENV)"
	@echo "  CLUSTER_NAME: $(CLUSTER_NAME)"

setup-gcp-auth:
	@echo "🔐 Setting up GCP authentication..."
	gcloud auth login
	gcloud config set project $(PROJECT_ID)
	gcloud auth application-default login

validate:
	@echo "✅ Validating configuration..."
	cd terraform && terraform validate
	cd kubernetes && kubectl apply --dry-run=client -k overlays/$(ENV)
	cd dbt && dbt compile --target=$(ENV) --profiles-dir=profiles
	@echo "✅ All configurations valid"
