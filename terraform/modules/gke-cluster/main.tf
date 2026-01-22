resource "google_container_cluster" "primary" {
  name     = var.cluster_name
  location = var.region
  
  # We can't create a cluster with no node pool defined, but we want to only use
  # separately managed node pools. So we create the smallest possible default
  # node pool and immediately delete it.
  remove_default_node_pool = true
  initial_node_count       = 1
  
  network    = var.network
  subnetwork = var.subnetwork
  
  deletion_protection = false
  
  # Workload Identity
  workload_identity_config {
    workload_pool = "${var.project_id}.svc.id.goog"
  }
  
  # Enable Autopilot features
  addons_config {
    http_load_balancing {
      disabled = false
    }
    horizontal_pod_autoscaling {
      disabled = false
    }
  }
  
  # IP allocation policy for VPC-native cluster
  ip_allocation_policy {
    cluster_secondary_range_name  = "gke-pods"
    services_secondary_range_name = "gke-services"
  }
  
  # Private cluster configuration
  private_cluster_config {
    enable_private_nodes    = true
    enable_private_endpoint = false
    master_ipv4_cidr_block  = "172.16.0.0/28"
  }
  
  # Maintenance window
  maintenance_policy {
    daily_maintenance_window {
      start_time = "03:00"
    }
  }
  
  # Resource labels
  resource_labels = {
    environment = var.environment
    managed_by  = "terraform"
  }
}

# Node pool for stateless services
resource "google_container_node_pool" "services" {
  name       = "services-pool"
  location   = var.region
  cluster    = google_container_cluster.primary.name
  
  autoscaling {
    min_node_count = var.node_pools["services"].min_count
    max_node_count = var.node_pools["services"].max_count
  }
  
  node_config {
    machine_type = var.node_pools["services"].machine_type
    disk_size_gb = var.node_pools["services"].disk_size_gb
    disk_type    = var.node_pools["services"].disk_type
    preemptible  = var.node_pools["services"].preemptible
    
    labels = {
      workload    = "services"
      environment = var.environment
    }
    
    taint {
      key    = "workload"
      value  = "services"
      effect = "NO_SCHEDULE"
    }
    
    # Workload Identity
    workload_metadata_config {
      mode = "GKE_METADATA"
    }
    
    oauth_scopes = [
      "https://www.googleapis.com/auth/cloud-platform"
    ]
  }
  
  management {
    auto_repair  = true
    auto_upgrade = true
  }
}

# Node pool for Kafka (stateful)
resource "google_container_node_pool" "kafka" {
  name       = "kafka-pool"
  location   = var.region
  cluster    = google_container_cluster.primary.name
  node_count = var.node_pools["kafka"].min_count
  
  node_config {
    machine_type = var.node_pools["kafka"].machine_type
    disk_size_gb = var.node_pools["kafka"].disk_size_gb
    disk_type    = var.node_pools["kafka"].disk_type
    
    labels = {
      workload    = "kafka"
      environment = var.environment
    }
    
    taint {
      key    = "workload"
      value  = "kafka"
      effect = "NO_SCHEDULE"
    }
    
    workload_metadata_config {
      mode = "GKE_METADATA"
    }
    
    oauth_scopes = [
      "https://www.googleapis.com/auth/cloud-platform"
    ]
  }
  
  management {
    auto_repair  = true
    auto_upgrade = true
  }
}

# Node pool for monitoring (preemptible for cost savings)
resource "google_container_node_pool" "monitoring" {
  name       = "monitoring-pool"
  location   = var.region
  cluster    = google_container_cluster.primary.name
  
  autoscaling {
    min_node_count = var.node_pools["monitoring"].min_count
    max_node_count = var.node_pools["monitoring"].max_count
  }
  
  node_config {
    machine_type = var.node_pools["monitoring"].machine_type
    disk_size_gb = var.node_pools["monitoring"].disk_size_gb
    disk_type    = var.node_pools["monitoring"].disk_type
    preemptible  = var.node_pools["monitoring"].preemptible
    
    labels = {
      workload    = "monitoring"
      environment = var.environment
    }
    
    taint {
      key    = "workload"
      value  = "monitoring"
      effect = "NO_SCHEDULE"
    }
    
    workload_metadata_config {
      mode = "GKE_METADATA"
    }
    
    oauth_scopes = [
      "https://www.googleapis.com/auth/cloud-platform"
    ]
  }
  
  management {
    auto_repair  = true
    auto_upgrade = true
  }
}
