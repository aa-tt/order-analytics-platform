variable "project_id" {
  description = "GCP Project ID"
  type        = string
}

variable "region" {
  description = "GCP Region"
  type        = string
  default     = "us-central1"
}

variable "environment" {
  description = "Environment name (dev, staging, prod)"
  type        = string
  validation {
    condition     = contains(["dev", "staging", "prod"], var.environment)
    error_message = "Environment must be dev, staging, or prod."
  }
}

variable "vpc_subnet_cidr" {
  description = "CIDR range for VPC subnet"
  type        = string
  default     = "10.0.0.0/20"
}

variable "vpc_secondary_ip_ranges" {
  description = "Secondary IP ranges for GKE pods and services"
  type = map(object({
    range_name    = string
    ip_cidr_range = string
  }))
  default = {
    pods = {
      range_name    = "gke-pods"
      ip_cidr_range = "10.1.0.0/16"
    }
    services = {
      range_name    = "gke-services"
      ip_cidr_range = "10.2.0.0/16"
    }
  }
}

variable "gke_node_pools" {
  description = "GKE node pool configurations"
  type = map(object({
    machine_type   = string
    disk_size_gb   = number
    disk_type      = string
    min_count      = number
    max_count      = number
    preemptible    = bool
    node_locations = list(string)
  }))
  default = {
    services = {
      machine_type   = "e2-standard-4"
      disk_size_gb   = 100
      disk_type      = "pd-standard"
      min_count      = 2
      max_count      = 10
      preemptible    = false
      node_locations = []
    }
    kafka = {
      machine_type   = "n2-highmem-2"
      disk_size_gb   = 200
      disk_type      = "pd-ssd"
      min_count      = 3
      max_count      = 3
      preemptible    = false
      node_locations = []
    }
    monitoring = {
      machine_type   = "e2-standard-2"
      disk_size_gb   = 50
      disk_type      = "pd-standard"
      min_count      = 1
      max_count      = 3
      preemptible    = true
      node_locations = []
    }
  }
}

variable "cloudsql_tier" {
  description = "Cloud SQL machine type"
  type        = string
  default     = "db-custom-2-7680"
}

variable "bigquery_datasets" {
  description = "BigQuery datasets to create"
  type = map(object({
    description             = string
    default_table_expiration_ms = number
    delete_contents_on_destroy  = bool
  }))
  default = {
    raw = {
      description                = "Raw ingested data"
      default_table_expiration_ms = 7776000000  # 90 days
      delete_contents_on_destroy  = false
    }
    staging = {
      description                = "Cleaned staging data"
      default_table_expiration_ms = 0
      delete_contents_on_destroy  = false
    }
    prod = {
      description                = "Production dimensional models"
      default_table_expiration_ms = 0
      delete_contents_on_destroy  = false
    }
  }
}

variable "gcs_bucket_names" {
  description = "GCS bucket names for data lake"
  type        = list(string)
  default     = ["data-lake", "dbt-artifacts", "airflow-logs", "terraform-state"]
}

variable "pubsub_topics" {
  description = "Pub/Sub topics to create"
  type = map(object({
    message_retention_duration = string
    subscription_ack_deadline  = number
  }))
  default = {
    order-events = {
      message_retention_duration = "86400s"  # 1 day
      subscription_ack_deadline  = 20
    }
    payment-events = {
      message_retention_duration = "86400s"
      subscription_ack_deadline  = 20
    }
    cdc-events = {
      message_retention_duration = "604800s"  # 7 days
      subscription_ack_deadline  = 60
    }
  }
}

variable "composer_pypi_packages" {
  description = "PyPI packages to install in Cloud Composer"
  type        = map(string)
  default = {
    "apache-airflow-providers-google" = ">=10.0.0"
    "dbt-bigquery"                    = ">=1.7.0"
    "great-expectations"              = ">=0.18.0"
    "soda-core-bigquery"              = ">=3.0.0"
    "pandas"                          = ">=2.0.0"
    "google-cloud-bigquery"           = ">=3.11.0"
  }
}

variable "service_accounts" {
  description = "Service accounts to create"
  type = map(object({
    display_name = string
    roles        = list(string)
  }))
  default = {
    gke-workload = {
      display_name = "GKE Workload Identity SA"
      roles = [
        "roles/bigquery.dataEditor",
        "roles/bigquery.jobUser",
        "roles/storage.objectAdmin",
        "roles/pubsub.publisher",
        "roles/pubsub.subscriber"
      ]
    }
    airflow = {
      display_name = "Airflow Service Account"
      roles = [
        "roles/bigquery.admin",
        "roles/storage.admin",
        "roles/dataflow.admin",
        "roles/composer.worker"
      ]
    }
    dataflow = {
      display_name = "Dataflow Service Account"
      roles = [
        "roles/dataflow.worker",
        "roles/bigquery.dataEditor",
        "roles/storage.objectAdmin"
      ]
    }
  }
}

variable "ui_image" {
  description = "Docker image for UI Cloud Run service"
  type        = string
  default     = "gcr.io/cloudrun/hello" # Placeholder, will be updated during deployment
}

variable "ui_min_instances" {
  description = "Minimum number of UI instances"
  type        = number
  default     = 1
}

variable "ui_max_instances" {
  description = "Maximum number of UI instances"
  type        = number
  default     = 10
}

variable "analytics_api_url" {
  description = "Analytics API URL"
  type        = string
  default     = "http://analytics-api:8086/api/v1"
}

variable "api_gateway_url" {
  description = "API Gateway URL"
  type        = string
  default     = "http://api-gateway:8080"
}
