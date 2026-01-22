resource "google_pubsub_topic" "topics" {
  for_each = var.topics
  
  name    = each.key
  project = var.project_id
  
  message_retention_duration = each.value.message_retention_duration
}

resource "google_pubsub_subscription" "subscriptions" {
  for_each = var.topics
  
  name    = "${each.key}-sub"
  topic   = google_pubsub_topic.topics[each.key].id
  project = var.project_id
  
  ack_deadline_seconds = each.value.subscription_ack_deadline
  
  retry_policy {
    minimum_backoff = "10s"
  }
}
