resource "google_composer_environment" "composer" {
  name    = "order-pipeline-${var.environment}"
  region  = var.region
  project = var.project_id
  
  config {
    software_config {
      image_version = "composer-3-airflow-2.10.5"
      
      pypi_packages = var.pypi_packages
      
      env_variables = {
        ENVIRONMENT = var.environment
      }
    }
    
    node_config {
      network         = var.network_id
      subnetwork      = var.subnetwork_id
      service_account = var.service_account
    }
    
    workloads_config {
      scheduler {
        cpu        = var.environment == "prod" ? 2 : 1
        memory_gb  = var.environment == "prod" ? 4 : 2
        storage_gb = 5
        count      = 1
      }
      
      web_server {
        cpu        = var.environment == "prod" ? 2 : 1
        memory_gb  = var.environment == "prod" ? 4 : 2
        storage_gb = 5
      }
      
      worker {
        cpu        = var.environment == "prod" ? 4 : 2
        memory_gb  = var.environment == "prod" ? 8 : 4
        storage_gb = 10
        min_count  = var.environment == "prod" ? 2 : 1
        max_count  = var.environment == "prod" ? 6 : 3
      }
    }
  }
}
