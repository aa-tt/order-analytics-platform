resource "google_storage_bucket" "buckets" {
  for_each = toset(var.bucket_names)
  
  name          = "${var.project_id}-${each.value}-${var.environment}"
  location      = var.region
  storage_class = "STANDARD"
  
  uniform_bucket_level_access = true
  
  versioning {
    enabled = true
  }
  
  lifecycle_rule {
    condition {
      age = 90
    }
    action {
      type = "Delete"
    }
  }
  
  labels = {
    environment = var.environment
    managed_by  = "terraform"
  }
}
