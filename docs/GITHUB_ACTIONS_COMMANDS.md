# GitHub Actions CI/CD Commands Quick Reference

## Initial Setup

### 1. Run Automated Setup Script (Recommended)
```bash
cd /Users/ananindy/code/order-analytics-platform
./scripts/setup-github-actions.sh
```

### 2. Manual Setup Commands

#### Create Service Account
```bash
export PROJECT_ID="order-analytics-platform"
export SA_NAME="github-actions-sa"

gcloud iam service-accounts create ${SA_NAME} \
  --display-name="GitHub Actions Service Account" \
  --project=${PROJECT_ID}
```

#### Grant IAM Roles
```bash
# Editor role (general resource management)
gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/editor"

# Container Admin (GKE management)
gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/container.admin"

# Service Account User (impersonation)
gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/iam.serviceAccountUser"

# Composer Admin (Airflow management)
gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/composer.admin"

# Storage Admin (GCS buckets)
gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/storage.admin"

# BigQuery Admin (dataset management)
gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/bigquery.admin"
```

#### Setup Workload Identity Federation
```bash
export POOL_NAME="github-actions-pool"
export PROVIDER_NAME="github-actions-provider"
export GITHUB_ORG="your-username"  # Change this
export GITHUB_REPO="order-analytics-platform"

# Create Workload Identity Pool
gcloud iam workload-identity-pools create ${POOL_NAME} \
  --location="global" \
  --display-name="GitHub Actions Pool" \
  --project=${PROJECT_ID}

# Create OIDC Provider
gcloud iam workload-identity-pools providers create-oidc ${PROVIDER_NAME} \
  --location="global" \
  --workload-identity-pool=${POOL_NAME} \
  --display-name="GitHub Actions Provider" \
  --attribute-mapping="google.subject=assertion.sub,attribute.actor=assertion.actor,attribute.repository=assertion.repository,attribute.repository_owner=assertion.repository_owner" \
  --issuer-uri="https://token.actions.githubusercontent.com" \
  --project=${PROJECT_ID}

# Get Project Number
export PROJECT_NUMBER=$(gcloud projects describe ${PROJECT_ID} --format='value(projectNumber)')

# Bind Service Account to Workload Identity
gcloud iam service-accounts add-iam-policy-binding \
  ${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com \
  --role="roles/iam.workloadIdentityUser" \
  --member="principalSet://iam.googleapis.com/projects/${PROJECT_NUMBER}/locations/global/workloadIdentityPools/${POOL_NAME}/attribute.repository/${GITHUB_ORG}/${GITHUB_REPO}" \
  --project=${PROJECT_ID}
```

#### Get Secrets for GitHub
```bash
# Get WIF Provider (for GitHub Secret: WIF_PROVIDER)
gcloud iam workload-identity-pools providers describe ${PROVIDER_NAME} \
  --location="global" \
  --workload-identity-pool=${POOL_NAME} \
  --format="value(name)" \
  --project=${PROJECT_ID}

# Service Account Email (for GitHub Secret: WIF_SERVICE_ACCOUNT)
echo "${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com"
```

## GitHub Repository Configuration

### Add Repository Secrets
Go to: `https://github.com/YOUR_ORG/order-analytics-platform/settings/secrets/actions`

Add these secrets:
```
WIF_PROVIDER=projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github-actions-pool/providers/github-actions-provider

WIF_SERVICE_ACCOUNT=github-actions-sa@order-analytics-platform.iam.gserviceaccount.com

API_BASE_URL=https://api.order-analytics-dev.example.com
```

### Create Environments
Go to: `https://github.com/YOUR_ORG/order-analytics-platform/settings/environments`

Create three environments:
1. **dev** - No protection
2. **staging** - Require 1 reviewer
3. **prod** - Require 2+ reviewers, limit to `main` branch

## Triggering Deployments

### Automatic Triggers
```bash
# Deploy to dev (push to main)
git checkout main
git add .
git commit -m "Deploy to dev"
git push origin main

# Create PR (will show Terraform plan in comments)
git checkout -b feature/my-feature
git add .
git commit -m "My feature"
git push origin feature/my-feature
# Then create PR on GitHub
```

### Manual Triggers via GitHub CLI
```bash
# Install GitHub CLI
brew install gh

# Authenticate
gh auth login

# Trigger deployment to dev
gh workflow run deploy-to-gcp.yml \
  --ref main \
  --field environment=dev

# Trigger deployment to staging
gh workflow run deploy-to-gcp.yml \
  --ref main \
  --field environment=staging

# Trigger deployment to prod
gh workflow run deploy-to-gcp.yml \
  --ref main \
  --field environment=prod

# List workflow runs
gh run list --workflow=deploy-to-gcp.yml

# Watch a specific run
gh run watch

# View logs
gh run view --log

# Download artifacts
gh run download <run-id>
```

### Manual Triggers via GitHub Web UI
1. Go to: `https://github.com/YOUR_ORG/order-analytics-platform/actions`
2. Click "Deploy to GCP"
3. Click "Run workflow"
4. Select branch: `main`
5. Select environment: `dev`, `staging`, or `prod`
6. Click "Run workflow"

## Monitoring and Debugging

### View Workflow Status
```bash
# List recent runs
gh run list --workflow=deploy-to-gcp.yml --limit 10

# View specific run details
gh run view <run-id>

# View logs for failed run
gh run view <run-id> --log-failed

# Re-run failed jobs
gh run rerun <run-id>

# Re-run failed jobs only
gh run rerun <run-id> --failed
```

### Check GCP Resources Created
```bash
# Check Terraform state
gsutil ls gs://order-analytics-platform-terraform-state/terraform/state/

# List GKE clusters
gcloud container clusters list --project=order-analytics-platform

# List Cloud Composer environments
gcloud composer environments list --locations=us-central1 --project=order-analytics-platform

# List BigQuery datasets
bq ls --project_id=order-analytics-platform

# Check deployed DAGs
gcloud composer environments run order-pipeline-dev \
  --location=us-central1 \
  dags list
```

### Debug Failed Deployments

#### Terraform Errors
```bash
# View Terraform state
cd terraform
terraform init \
  -backend-config="bucket=order-analytics-platform-terraform-state" \
  -backend-config="prefix=terraform/state/dev"

terraform plan -var-file=environments/dev/terraform.tfvars

# Force unlock if state is locked
terraform force-unlock <LOCK_ID>
```

#### Kubernetes Errors
```bash
# Get GKE credentials
gcloud container clusters get-credentials order-analytics-dev \
  --region=us-central1 \
  --project=order-analytics-platform

# Check pod status
kubectl get pods -n order-system

# View pod logs
kubectl logs -n order-system <pod-name>

# Describe pod for events
kubectl describe pod -n order-system <pod-name>

# Check rollout status
kubectl rollout status deployment/order-service -n order-system
```

#### dbt Errors
```bash
# Check dbt artifacts in GCS
gsutil ls gs://order-analytics-platform-dbt-artifacts/

# Download and view run results
gsutil cp gs://order-analytics-platform-dbt-artifacts/run_results.json .
cat run_results.json | jq '.results[] | select(.status=="error")'
```

#### Airflow/Composer Errors
```bash
# View Composer environment details
gcloud composer environments describe order-pipeline-dev \
  --location=us-central1 \
  --project=order-analytics-platform

# Check DAG status
gcloud composer environments run order-pipeline-dev \
  --location=us-central1 \
  dags list-runs -d daily_etl_pipeline

# View task logs
gcloud composer environments run order-pipeline-dev \
  --location=us-central1 \
  tasks logs daily_etl_pipeline <task-id> <date>
```

## Workflow Customization

### Modify Workflow File
```bash
# Edit workflow
vim .github/workflows/deploy-to-gcp.yml

# Validate workflow syntax
gh workflow view deploy-to-gcp.yml

# List all workflows
gh workflow list
```

### Add New Environment
```bash
# 1. Create new tfvars file
cp terraform/environments/dev/terraform.tfvars terraform/environments/uat/terraform.tfvars
vim terraform/environments/uat/terraform.tfvars

# 2. Create GitHub environment
# Go to: Settings → Environments → New environment → "uat"

# 3. Update workflow to include uat in environment options
# Edit .github/workflows/deploy-to-gcp.yml
```

### Skip Specific Jobs
```bash
# Add [skip ci] to commit message to skip all jobs
git commit -m "Update README [skip ci]"

# Add [skip terraform] to skip only Terraform jobs
git commit -m "Update UI [skip terraform]"
```

## Cost Management

### View Workflow Usage
```bash
# Get Actions usage
gh api /repos/YOUR_ORG/order-analytics-platform/actions/runs \
  --jq '.workflow_runs[].billable'

# View storage usage for artifacts
gh api /repos/YOUR_ORG/order-analytics-platform/actions/artifacts \
  --jq '[.artifacts[].size_in_bytes] | add'
```

### Cleanup Old Artifacts
```bash
# List artifacts
gh api repos/YOUR_ORG/order-analytics-platform/actions/artifacts

# Delete old artifacts (older than 30 days)
gh api repos/YOUR_ORG/order-analytics-platform/actions/artifacts \
  --jq '.artifacts[] | select(.created_at < (now - 2592000 | todate)) | .id' \
  | xargs -I {} gh api -X DELETE repos/YOUR_ORG/order-analytics-platform/actions/artifacts/{}
```

## Security Best Practices

### Rotate Service Account Keys (if using keys instead of WIF)
```bash
# List existing keys
gcloud iam service-accounts keys list \
  --iam-account=github-actions-sa@order-analytics-platform.iam.gserviceaccount.com

# Delete old key
gcloud iam service-accounts keys delete <KEY_ID> \
  --iam-account=github-actions-sa@order-analytics-platform.iam.gserviceaccount.com

# Create new key
gcloud iam service-accounts keys create new-key.json \
  --iam-account=github-actions-sa@order-analytics-platform.iam.gserviceaccount.com

# Update GitHub secret with new key
cat new-key.json | base64
```

### Audit IAM Permissions
```bash
# List all permissions for service account
gcloud projects get-iam-policy order-analytics-platform \
  --flatten="bindings[].members" \
  --format="table(bindings.role)" \
  --filter="bindings.members:github-actions-sa@order-analytics-platform.iam.gserviceaccount.com"

# Remove unnecessary role
gcloud projects remove-iam-policy-binding order-analytics-platform \
  --member="serviceAccount:github-actions-sa@order-analytics-platform.iam.gserviceaccount.com" \
  --role="roles/ROLE_TO_REMOVE"
```

## Rollback Procedures

### Rollback via GitHub Actions
```bash
# Find previous successful deployment
gh run list --workflow=deploy-to-gcp.yml --status=success --limit 5

# Re-run previous successful deployment
gh run rerun <previous-run-id>
```

### Manual Rollback
```bash
# Revert to previous Terraform state
cd terraform
terraform state pull > backup.tfstate
terraform state push previous.tfstate
terraform apply -var-file=environments/dev/terraform.tfvars

# Rollback Kubernetes deployment
kubectl rollout undo deployment/order-service -n order-system

# Restore previous dbt models
dbt run --select model_name --vars '{version: previous}'
```

## Additional Resources

- GitHub Actions Documentation: https://docs.github.com/en/actions
- Workload Identity Federation: https://cloud.google.com/iam/docs/workload-identity-federation
- GCP IAM Best Practices: https://cloud.google.com/iam/docs/best-practices
- Terraform GitHub Actions: https://github.com/hashicorp/setup-terraform

## Support

For issues with GitHub Actions setup:
1. Check workflow logs: `gh run view --log`
2. Verify IAM permissions: `gcloud projects get-iam-policy`
3. Test authentication locally: `gcloud auth application-default login`
4. Review documentation: `docs/GITHUB_ACTIONS_SETUP.md`
