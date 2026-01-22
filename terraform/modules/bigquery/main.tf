resource "google_bigquery_dataset" "datasets" {
  for_each = var.datasets
  
  dataset_id = "${each.key}_${var.environment}"
  project    = var.project_id
  location   = var.region
  
  description = each.value.description
  default_table_expiration_ms = each.value.default_table_expiration_ms
  delete_contents_on_destroy  = each.value.delete_contents_on_destroy
  
  labels = {
    environment = var.environment
    layer       = each.key
    managed_by  = "terraform"
  }
}

# Raw Orders Table
resource "google_bigquery_table" "raw_orders" {
  dataset_id = google_bigquery_dataset.datasets["raw"].dataset_id
  table_id   = "orders"
  
  description = "Raw orders data from operational database"
  
  time_partitioning {
    type          = "DAY"
    field         = "created_at"
    expiration_ms = 7776000000  # 90 days
  }
  
  clustering = ["customer_id", "status"]
  
  schema = jsonencode([
    {
      name = "order_id"
      type = "INT64"
      mode = "REQUIRED"
      description = "Unique order identifier"
    },
    {
      name = "customer_id"
      type = "INT64"
      mode = "REQUIRED"
      description = "Customer identifier"
    },
    {
      name = "total_amount"
      type = "NUMERIC"
      mode = "REQUIRED"
      description = "Total order amount"
    },
    {
      name = "status"
      type = "STRING"
      mode = "REQUIRED"
      description = "Order status (PENDING, CONFIRMED, SHIPPED, DELIVERED, CANCELLED)"
    },
    {
      name = "created_at"
      type = "TIMESTAMP"
      mode = "REQUIRED"
      description = "Order creation timestamp"
    },
    {
      name = "updated_at"
      type = "TIMESTAMP"
      mode = "NULLABLE"
      description = "Last update timestamp"
    },
    {
      name = "metadata"
      type = "JSON"
      mode = "NULLABLE"
      description = "Additional order metadata (payment method, shipping address, etc.)"
    },
    {
      name = "partition_date"
      type = "DATE"
      mode = "REQUIRED"
      description = "Partition date for data organization"
    }
  ])
}

# Raw Payments Table
resource "google_bigquery_table" "raw_payments" {
  dataset_id = google_bigquery_dataset.datasets["raw"].dataset_id
  table_id   = "payments"
  
  time_partitioning {
    type  = "DAY"
    field = "payment_date"
  }
  
  clustering = ["order_id", "payment_status"]
  
  schema = jsonencode([
    {
      name = "payment_id"
      type = "INT64"
      mode = "REQUIRED"
    },
    {
      name = "order_id"
      type = "INT64"
      mode = "REQUIRED"
    },
    {
      name = "amount"
      type = "NUMERIC"
      mode = "REQUIRED"
    },
    {
      name = "payment_method"
      type = "STRING"
      mode = "REQUIRED"
    },
    {
      name = "payment_status"
      type = "STRING"
      mode = "REQUIRED"
    },
    {
      name = "payment_date"
      type = "TIMESTAMP"
      mode = "REQUIRED"
    }
  ])
}

# Materialized View for Order Analytics
resource "google_bigquery_table" "mv_order_analytics" {
  dataset_id = google_bigquery_dataset.datasets["prod"].dataset_id
  table_id   = "mv_order_analytics"
  
  materialized_view {
    query = <<-SQL
      SELECT 
        DATE(created_at) as order_date,
        COUNT(*) as total_orders,
        SUM(total_amount) as total_revenue,
        AVG(total_amount) as avg_order_value,
        COUNTIF(status = 'COMPLETED') as completed_orders,
        COUNTIF(status = 'CANCELLED') as cancelled_orders
      FROM `${var.project_id}.raw_${var.environment}.orders`
      GROUP BY order_date
    SQL
    
    enable_refresh = true
    refresh_interval_ms = 300000  # 5 minutes
  }
  
  depends_on = [google_bigquery_table.raw_orders]
}

# Scheduled Query for Daily Aggregates
resource "google_bigquery_data_transfer_config" "daily_aggregates" {
  display_name           = "daily-order-aggregates-${var.environment}"
  location               = var.region
  data_source_id         = "scheduled_query"
  schedule               = "every day 02:00"
  destination_dataset_id = google_bigquery_dataset.datasets["prod"].dataset_id
  service_account_name   = var.service_account_email
  
  params = {
    query = <<-SQL
      INSERT INTO `${var.project_id}.prod_${var.environment}.agg_daily_revenue`
      SELECT
        DATE(created_at) AS revenue_date,
        COUNT(DISTINCT order_id) AS total_orders,
        COUNT(DISTINCT customer_id) AS unique_customers,
        SUM(total_amount) AS total_revenue,
        AVG(total_amount) AS avg_order_value
      FROM `${var.project_id}.staging_${var.environment}.orders`
      WHERE DATE(created_at) = CURRENT_DATE() - 1
      GROUP BY revenue_date
    SQL
    
    destination_table_name_template = "agg_daily_revenue"
    write_disposition               = "WRITE_APPEND"
  }
}

# BigQuery Dataset IAM
resource "google_bigquery_dataset_iam_member" "data_editor" {
  for_each = var.service_account_email != "" ? toset(["raw", "staging", "prod"]) : toset([])
  
  dataset_id = google_bigquery_dataset.datasets[each.key].dataset_id
  role       = "roles/bigquery.dataEditor"
  member     = "serviceAccount:${var.service_account_email}"
}
