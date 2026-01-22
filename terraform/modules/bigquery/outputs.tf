output "dataset_ids" {
  description = "Map of dataset IDs"
  value = {
    for k, v in google_bigquery_dataset.datasets : k => v.dataset_id
  }
}

output "raw_orders_table_id" {
  description = "Raw orders table ID"
  value       = google_bigquery_table.raw_orders.table_id
}

output "mv_order_analytics_id" {
  description = "Materialized view ID"
  value       = google_bigquery_table.mv_order_analytics.table_id
}
