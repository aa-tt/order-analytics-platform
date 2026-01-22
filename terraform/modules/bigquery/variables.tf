variable "project_id" {
  description = "GCP Project ID"
  type        = string
}

variable "region" {
  description = "GCP Region"
  type        = string
}

variable "environment" {
  description = "Environment name"
  type        = string
}

variable "service_account_email" {
  description = "Service account email for BigQuery operations"
  type        = string
  default     = ""
}

variable "datasets" {
  description = "BigQuery datasets configuration"
  type = map(object({
    description                = string
    default_table_expiration_ms = number
    delete_contents_on_destroy  = bool
  }))
}
