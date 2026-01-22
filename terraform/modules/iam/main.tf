resource "google_service_account" "accounts" {
  for_each = var.service_accounts
  
  account_id   = each.key
  display_name = each.value.display_name
  project      = var.project_id
}

resource "google_project_iam_member" "roles" {
  for_each = {
    for pair in flatten([
      for sa_name, sa_config in var.service_accounts : [
        for role in sa_config.roles : {
          key     = "${sa_name}-${role}"
          sa_name = sa_name
          role    = role
        }
      ]
    ]) : pair.key => pair
  }
  
  project = var.project_id
  role    = each.value.role
  member  = "serviceAccount:${google_service_account.accounts[each.value.sa_name].email}"
}
