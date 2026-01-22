variable "project_id" {
  type = string
}

variable "region" {
  type = string
}

variable "environment" {
  type = string
}

variable "network_id" {
  type = string
}

variable "subnetwork_id" {
  description = "Subnetwork ID for Composer"
  type        = string
}

variable "service_account" {
  description = "Service account email for Composer"
  type        = string
}

variable "pypi_packages" {
  type = map(string)
}
