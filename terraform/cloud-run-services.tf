# Cloud Run Services Configuration
# All microservices deployed to Cloud Run

locals {
  services = {
    order-service = {
      port     = 8081
      cpu      = "1000m"
      memory   = "512Mi"
      env_vars = {
        SPRING_DATASOURCE_URL      = "jdbc:postgresql://${module.cloud_sql.connection_name}/orders_db"
        SPRING_DATASOURCE_USERNAME = "orders_user"
        SPRING_KAFKA_BOOTSTRAP_SERVERS = "your-kafka-bootstrap:9092"
        REDIS_HOST                 = "redis-service"
        ENVIRONMENT                = var.environment
      }
    }
    payment-service = {
      port     = 8082
      cpu      = "1000m"
      memory   = "512Mi"
      env_vars = {
        SPRING_DATASOURCE_URL      = "jdbc:postgresql://${module.cloud_sql.connection_name}/payments_db"
        SPRING_DATASOURCE_USERNAME = "payments_user"
        SPRING_KAFKA_BOOTSTRAP_SERVERS = "your-kafka-bootstrap:9092"
        ENVIRONMENT                = var.environment
      }
    }
    inventory-service = {
      port     = 8083
      cpu      = "1000m"
      memory   = "512Mi"
      env_vars = {
        SPRING_DATASOURCE_URL      = "jdbc:postgresql://${module.cloud_sql.connection_name}/inventory_db"
        SPRING_DATASOURCE_USERNAME = "inventory_user"
        SPRING_KAFKA_BOOTSTRAP_SERVERS = "your-kafka-bootstrap:9092"
        ENVIRONMENT                = var.environment
      }
    }
    shipping-service = {
      port     = 8084
      cpu      = "1000m"
      memory   = "512Mi"
      env_vars = {
        SPRING_DATASOURCE_URL      = "jdbc:postgresql://${module.cloud_sql.connection_name}/shipping_db"
        SPRING_DATASOURCE_USERNAME = "shipping_user"
        SPRING_KAFKA_BOOTSTRAP_SERVERS = "your-kafka-bootstrap:9092"
        ENVIRONMENT                = var.environment
      }
    }
    saga-coordinator = {
      port     = 8085
      cpu      = "500m"
      memory   = "256Mi"
      env_vars = {
        SPRING_KAFKA_BOOTSTRAP_SERVERS = "your-kafka-bootstrap:9092"
        ENVIRONMENT                = var.environment
      }
    }
    analytics-api = {
      port     = 8086
      cpu      = "1000m"
      memory   = "512Mi"
      env_vars = {
        GCP_PROJECT_ID    = var.project_id
        BIGQUERY_DATASET  = "order_analytics"
        BIGQUERY_ENABLED  = "false"
        ENVIRONMENT       = var.environment
      }
    }
    api-gateway = {
      port     = 8080
      cpu      = "1000m"
      memory   = "512Mi"
      env_vars = {
        ORDER_SERVICE_HOST     = google_cloud_run_v2_service.services["order-service"].uri
        PAYMENT_SERVICE_HOST   = google_cloud_run_v2_service.services["payment-service"].uri
        INVENTORY_SERVICE_HOST = google_cloud_run_v2_service.services["inventory-service"].uri
        SHIPPING_SERVICE_HOST  = google_cloud_run_v2_service.services["shipping-service"].uri
        ANALYTICS_API_HOST     = google_cloud_run_v2_service.services["analytics-api"].uri
        REDIS_HOST             = "redis-service"
        ENVIRONMENT            = var.environment
      }
    }
  }
}

# Cloud Run Services
resource "google_cloud_run_v2_service" "services" {
  for_each = local.services

  name     = "${each.key}-${var.environment}"
  location = var.region
  project  = var.project_id

  template {
    scaling {
      min_instance_count = 0  # Scale to zero when not in use
      max_instance_count = 10
    }

    containers {
      image = "gcr.io/${var.project_id}/${each.key}:latest"

      resources {
        limits = {
          cpu    = each.value.cpu
          memory = each.value.memory
        }
      }

      dynamic "env" {
        for_each = each.value.env_vars
        content {
          name  = env.key
          value = env.value
        }
      }

      ports {
        container_port = each.value.port
      }

      # Health checks
      startup_probe {
        http_get {
          path = "/actuator/health"
          port = each.value.port
        }
        initial_delay_seconds = 10
        timeout_seconds       = 3
        period_seconds        = 10
        failure_threshold     = 3
      }

      liveness_probe {
        http_get {
          path = "/actuator/health/liveness"
          port = each.value.port
        }
        initial_delay_seconds = 30
        timeout_seconds       = 3
        period_seconds        = 10
        failure_threshold     = 3
      }
    }

    # VPC connector for Cloud SQL access
    vpc_access {
      connector = module.vpc.vpc_connector_id
      egress    = "PRIVATE_RANGES_ONLY"
    }
  }

  traffic {
    type    = "TRAFFIC_TARGET_ALLOCATION_TYPE_LATEST"
    percent = 100
  }

  lifecycle {
    ignore_changes = [
      template[0].containers[0].image,
    ]
  }

  depends_on = [google_project_service.run_api]
}

# Allow unauthenticated access (configure based on your security requirements)
resource "google_cloud_run_v2_service_iam_member" "public_access" {
  for_each = local.services

  location = google_cloud_run_v2_service.services[each.key].location
  project  = google_cloud_run_v2_service.services[each.key].project
  name     = google_cloud_run_v2_service.services[each.key].name
  role     = "roles/run.invoker"
  member   = "allUsers"
}

# Enable required APIs
resource "google_project_service" "run_api" {
  project = var.project_id
  service = "run.googleapis.com"

  disable_on_destroy = false
}

# Outputs
output "service_urls" {
  description = "URLs of deployed Cloud Run services"
  value = {
    for name, service in google_cloud_run_v2_service.services :
    name => service.uri
  }
}

output "api_gateway_url" {
  description = "API Gateway URL"
  value       = google_cloud_run_v2_service.services["api-gateway"].uri
}
