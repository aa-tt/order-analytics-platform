variable "project_id" {
  type = string
}

variable "region" {
  type = string
}

variable "topics" {
  type = map(object({
    message_retention_duration = string
    subscription_ack_deadline  = number
  }))
}
