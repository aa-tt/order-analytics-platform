variable "project_id" {
  type = string
}

variable "environment" {
  type = string
}

variable "region" {
  type = string
}

variable "vpc_name" {
  type = string
}

variable "subnet_cidr" {
  type = string
}

variable "secondary_ip_ranges" {
  type = map(object({
    range_name    = string
    ip_cidr_range = string
  }))
}
