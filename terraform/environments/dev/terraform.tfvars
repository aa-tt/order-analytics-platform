project_id  = "order-analytics-platform"
region      = "asia-south1"
environment = "dev"

vpc_subnet_cidr = "10.0.0.0/20"

vpc_secondary_ip_ranges = {
  pods = {
    range_name    = "gke-pods"
    ip_cidr_range = "10.1.0.0/16"
  }
  services = {
    range_name    = "gke-services"
    ip_cidr_range = "10.2.0.0/16"
  }
}

gke_node_pools = {
  services = {
    machine_type   = "e2-standard-2"  # Smaller for dev
    disk_size_gb   = 50
    disk_type      = "pd-standard"
    min_count      = 1
    max_count      = 3
    preemptible    = true  # Cost savings for dev
    node_locations = []
  }
  kafka = {
    machine_type   = "n2-highmem-2"
    disk_size_gb   = 100
    disk_type      = "pd-ssd"
    min_count      = 1  # Smaller for dev
    max_count      = 1
    preemptible    = false
    node_locations = []
  }
  monitoring = {
    machine_type   = "e2-standard-2"
    disk_size_gb   = 30
    disk_type      = "pd-standard"
    min_count      = 1
    max_count      = 2
    preemptible    = true
    node_locations = []
  }
}

cloudsql_tier = "db-custom-1-3840"  # Smaller for dev

bigquery_datasets = {
  raw = {
    description                = "Raw ingested data (dev)"
    default_table_expiration_ms = 2592000000  # 30 days for dev
    delete_contents_on_destroy  = true  # Allow deletion in dev
  }
  staging = {
    description                = "Cleaned staging data (dev)"
    default_table_expiration_ms = null
    delete_contents_on_destroy  = true
  }
  prod = {
    description                = "Production dimensional models (dev)"
    default_table_expiration_ms = null
    delete_contents_on_destroy  = true
  }
}

gcs_bucket_names = ["data-lake", "dbt-artifacts", "airflow-logs"]

pubsub_topics = {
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

composer_pypi_packages = {
  "apache-airflow-providers-google" = ">=10.0.0"
  "dbt-bigquery"                    = ">=1.7.0"
  "great-expectations"              = ">=0.18.0"
  "soda-core-bigquery"              = ">=3.0.0"
  "pandas"                          = ">=2.0.0"
  "google-cloud-bigquery"           = ">=3.11.0"
}

service_accounts = {
  gke-workload = {
    display_name = "GKE Workload Identity SA (Dev)"
    roles = [
      "roles/bigquery.dataEditor",
      "roles/bigquery.jobUser",
      "roles/storage.objectAdmin",
      "roles/pubsub.publisher",
      "roles/pubsub.subscriber"
    ]
  }
  airflow = {
    display_name = "Airflow Service Account (Dev)"
    roles = [
      "roles/bigquery.admin",
      "roles/storage.admin",
      "roles/dataflow.admin",
      "roles/composer.worker"
    ]
  }
  dataflow = {
    display_name = "Dataflow Service Account (Dev)"
    roles = [
      "roles/dataflow.worker",
      "roles/bigquery.dataEditor",
      "roles/storage.objectAdmin"
    ]
  }
}
