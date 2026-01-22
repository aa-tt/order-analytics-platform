resource "google_sql_database_instance" "postgres" {
  name             = "order-db-${var.environment}"
  database_version = "POSTGRES_15"
  region           = var.region
  project          = var.project_id
  
  settings {
    tier = var.tier
    
    ip_configuration {
      ipv4_enabled    = false
      private_network = var.network_id
    }
    
    backup_configuration {
      enabled                        = true
      start_time                     = "03:00"
      point_in_time_recovery_enabled = true
    }
    
    database_flags {
      name  = "max_connections"
      value = "200"
    }
  }
  
  deletion_protection = var.environment == "prod" ? true : false
}

resource "google_sql_database" "orders" {
  name     = "orders"
  instance = google_sql_database_instance.postgres.name
  project  = var.project_id
}
