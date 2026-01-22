variable "project_id" {
  type = string
}

variable "environment" {
  type = string
}

variable "region" {
  type = string
}

variable "cluster_name" {
  type = string
}

variable "network" {
  type = string
}

variable "subnetwork" {
  type = string
}

variable "node_pools" {
  type = map(object({
    machine_type   = string
    disk_size_gb   = number
    disk_type      = string
    min_count      = number
    max_count      = number
    preemptible    = bool
    node_locations = list(string)
  }))
}
