output "network_name" {
  value = google_compute_network.vpc.name
}

output "network_id" {
  value = google_compute_network.vpc.id
}

output "subnet_name" {
  value = google_compute_subnetwork.subnet.name
}

output "subnet_id" {
  value = google_compute_subnetwork.subnet.id
}

output "private_vpc_connection" {
  value = google_service_networking_connection.private_vpc_connection.network
}
output "vpc_connector_id" {
  value       = google_vpc_access_connector.connector.id
  description = "VPC Access Connector ID for Cloud Run services"
}

output "vpc_connector_name" {
  value       = google_vpc_access_connector.connector.name
  description = "VPC Access Connector name for Cloud Run services"
}