terraform {
  required_version = ">= 1.5.0"
  
  required_providers {
    google = {
      source  = "hashicorp/google"
      version = "~> 5.0"
    }
    google-beta = {
      source  = "hashicorp/google-beta"
      version = "~> 5.0"
    }
  }
  
  backend "gcs" {
    bucket = "order-analytics-platform-tfstate-20260123"
    prefix = "terraform/state"
  }
}

provider "google" {
  project = var.project_id
  region  = var.region
}

provider "google-beta" {
  project = var.project_id
  region  = var.region
}

# Locals
locals {
  environment = var.environment
  project_id  = var.project_id
  region      = var.region
  zone        = "${var.region}-a"
  
  labels = {
    environment = var.environment
    project     = "order-analytics"
    managed_by  = "terraform"
  }
}

# VPC Network
module "vpc" {
  source = "./modules/vpc"
  
  project_id  = var.project_id
  environment = var.environment
  region      = var.region
  
  vpc_name            = "order-analytics-vpc-${var.environment}"
  subnet_cidr         = var.vpc_subnet_cidr
  secondary_ip_ranges = var.vpc_secondary_ip_ranges
}

# Cloud SQL (PostgreSQL)
module "cloud_sql" {
  source = "./modules/cloud-sql"
  
  project_id  = var.project_id
  environment = var.environment
  region      = var.region
  tier        = var.cloudsql_tier
  network_id  = module.vpc.network_id
  
  depends_on = [module.vpc]
}

# BigQuery
module "bigquery" {
  source = "./modules/bigquery"
  
  project_id  = var.project_id
  environment = var.environment
  region      = var.region
  
  datasets              = var.bigquery_datasets
  service_account_email = module.iam.service_account_emails["airflow"]
  
  depends_on = [module.iam]
}

# GCS Buckets (Data Lake)
module "gcs_buckets" {
  source = "./modules/gcs-buckets"
  
  project_id  = var.project_id
  environment = var.environment
  region      = var.region
  
  bucket_names = var.gcs_bucket_names
}

# Pub/Sub
module "pubsub" {
  source = "./modules/pubsub"
  
  project_id = var.project_id
  region     = var.region
  topics     = var.pubsub_topics
}

# Cloud Composer (Airflow)
module "composer" {
  source = "./modules/composer"
  
  project_id      = var.project_id
  environment     = var.environment
  region          = var.region
  network_id      = module.vpc.network_id
  subnetwork_id   = module.vpc.subnet_id
  service_account = module.iam.service_account_emails["airflow"]
  pypi_packages   = var.composer_pypi_packages
  
  depends_on = [module.iam, module.vpc]
}

# IAM Service Accounts
module "iam" {
  source = "./modules/iam"
  
  project_id       = var.project_id
  service_accounts = var.service_accounts
}

# Cloud Run (UI)
module "cloud_run" {
  source = "./modules/cloud-run"
  
  project_id  = var.project_id
  environment = var.environment
  region      = var.region
  
  service_name = "ui"
  image        = var.ui_image
  
  min_instances = var.ui_min_instances
  max_instances = var.ui_max_instances
  
  env_vars = {
    VITE_ANALYTICS_API_URL = var.analytics_api_url
    VITE_API_GATEWAY_URL   = var.api_gateway_url
  }
  
  allow_unauthenticated = true
}

# Outputs
output "cloudsql_connection_name" {
  value = module.cloud_sql.connection_name
}

output "bigquery_datasets" {
  value = module.bigquery.dataset_ids
}

output "gcs_bucket_names" {
  value = module.gcs_buckets.bucket_names
}

output "composer_airflow_uri" {
  value = module.composer.airflow_uri
}

output "cloud_run_ui_url" {
  value       = module.cloud_run.service_url
  description = "URL of the Cloud Run UI service"
}

output "cloud_run_service_urls" {
  value       = { for name, url in google_cloud_run_v2_service.services : name => url.uri }
  description = "URLs of all Cloud Run microservices"
}

output "api_gateway_url" {
  value       = google_cloud_run_v2_service.services["api-gateway"].uri
  description = "API Gateway Cloud Run URL"
}
