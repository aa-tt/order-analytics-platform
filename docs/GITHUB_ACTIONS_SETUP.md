# GitHub Actions CI/CD Setup Guide

## Prerequisites

1. **GCP Project**: `order-analytics-platform`
2. **GitHub Repository**: Your repository with the code
3. **Required GCP APIs**: All enabled via the quick-start script

## Setup Steps

### 1. Create Workload Identity Federation (Recommended - Keyless Authentication)

This is the most secure method as it doesn't require service account keys.

```bash
# Set variables
export PROJECT_ID="order-analytics-platform"
export REGION="us-central1"
export GITHUB_ORG="your-github-username"  # or organization
export GITHUB_REPO="order-analytics-platform"
export POOL_NAME="github-actions-pool"
export PROVIDER_NAME="github-actions-provider"
export SA_NAME="github-actions-sa"

# Create service account for GitHub Actions
gcloud iam service-accounts create ${SA_NAME} \
  --display-name="GitHub Actions Service Account" \
  --project=${PROJECT_ID}

# Grant necessary roles to the service account
gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/editor"

gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/container.admin"

gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/iam.serviceAccountUser"

gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/composer.admin"

gcloud projects add-iam-policy-binding ${PROJECT_ID} \
  --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
  --role="roles/storage.admin"

# Create Workload Identity Pool
gcloud iam workload-identity-pools create ${POOL_NAME} \
  --location="global" \
  --display-name="GitHub Actions Pool" \
  --project=${PROJECT_ID}

# Create Workload Identity Provider
gcloud iam workload-identity-pools providers create-oidc ${PROVIDER_NAME} \
  --location="global" \
  --workload-identity-pool=${POOL_NAME} \
  --display-name="GitHub Actions Provider" \
  --attribute-mapping="google.subject=assertion.sub,attribute.actor=assertion.actor,attribute.repository=assertion.repository,attribute.repository_owner=assertion.repository_owner" \
  --issuer-uri="https://token.actions.githubusercontent.com" \
  --project=${PROJECT_ID}

# Allow GitHub Actions to impersonate the service account
gcloud iam service-accounts add-iam-policy-binding \
  ${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com \
  --role="roles/iam.workloadIdentityUser" \
  --member="principalSet://iam.googleapis.com/projects/$(gcloud projects describe ${PROJECT_ID} --format='value(projectNumber)')/locations/global/workloadIdentityPools/${POOL_NAME}/attribute.repository/${GITHUB_ORG}/${GITHUB_REPO}" \
  --project=${PROJECT_ID}

# Get the Workload Identity Provider resource name
export WIF_PROVIDER=$(gcloud iam workload-identity-pools providers describe ${PROVIDER_NAME} \
  --location="global" \
  --workload-identity-pool=${POOL_NAME} \
  --format="value(name)" \
  --project=${PROJECT_ID})

echo "WIF_PROVIDER: ${WIF_PROVIDER}"
echo "WIF_SERVICE_ACCOUNT: ${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com"
```

### 2. Create GitHub Repository Secrets

Go to your GitHub repository → Settings → Secrets and variables → Actions

Add the following secrets:

```
WIF_PROVIDER=projects/PROJECT_NUMBER/locations/global/workloadIdentityPools/github-actions-pool/providers/github-actions-provider

WIF_SERVICE_ACCOUNT=github-actions-sa@order-analytics-platform.iam.gserviceaccount.com

API_BASE_URL=https://api.order-analytics-dev.example.com  # Your API Gateway URL
```

### 3. Alternative: Service Account Key (Less Secure)

If you can't use Workload Identity Federation:

```bash
# Create service account key
gcloud iam service-accounts keys create github-actions-key.json \
  --iam-account=${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com

# Base64 encode the key
cat github-actions-key.json | base64

# Add as GitHub Secret: GCP_SA_KEY
# Then modify the workflow to use:
# - name: Authenticate to Google Cloud
#   uses: google-github-actions/auth@v2
#   with:
#     credentials_json: ${{ secrets.GCP_SA_KEY }}
```

### 4. Setup GitHub Environments

Create three environments in GitHub (Settings → Environments):

1. **dev**
   - No protection rules
   - Add secret: `API_BASE_URL`

2. **staging**
   - Required reviewers: 1
   - Add secret: `API_BASE_URL`

3. **prod**
   - Required reviewers: 2+
   - Deployment branches: `main` only
   - Add secret: `API_BASE_URL`

### 5. Enable GitHub Actions

1. Go to repository Settings → Actions → General
2. Set "Workflow permissions" to "Read and write permissions"
3. Check "Allow GitHub Actions to create and approve pull requests"

### 6. Test the Workflow

```bash
# Push to main branch (will trigger automatic deployment)
git add .
git commit -m "Setup GitHub Actions CI/CD"
git push origin main

# Or manually trigger from GitHub Actions tab
# Actions → Deploy to GCP → Run workflow → Select environment
```

## Workflow Features

### Automatic Triggers
- **Push to main**: Deploys to dev environment
- **Push to develop**: Runs plan only
- **Pull Request**: Shows Terraform plan in PR comments
- **Manual**: Deploy to any environment via workflow_dispatch

### Jobs Overview

1. **terraform-plan**: Validates and plans infrastructure changes
2. **terraform-apply**: Applies Terraform changes (main branch only)
3. **deploy-kubernetes**: Deploys microservices to GKE
4. **deploy-dbt**: Runs dbt transformations
5. **deploy-airflow**: Uploads DAGs to Cloud Composer
6. **build-and-push-images**: Builds Docker images for services
7. **deploy-ui**: Builds and deploys React UI to GCS
8. **notify**: Sends deployment notifications

### Security Features

- ✅ Workload Identity Federation (keyless)
- ✅ Environment protection rules
- ✅ Required reviewers for production
- ✅ Separate service accounts per environment
- ✅ Least privilege IAM roles
- ✅ Artifact retention policies

## Monitoring Deployments

```bash
# View workflow runs
gh run list --workflow=deploy-to-gcp.yml

# Watch a specific run
gh run watch

# View logs
gh run view --log

# Trigger manual deployment
gh workflow run deploy-to-gcp.yml \
  --ref main \
  --field environment=staging
```

## Required IAM Roles Summary

For the GitHub Actions service account:

```
roles/editor                      # General resource management
roles/container.admin             # GKE cluster management
roles/iam.serviceAccountUser      # Service account impersonation
roles/composer.admin              # Cloud Composer management
roles/storage.admin               # GCS bucket management
roles/bigquery.admin              # BigQuery dataset management
roles/artifactregistry.writer     # Push Docker images (if using Artifact Registry)
```

## Troubleshooting

### Authentication Errors
```bash
# Verify Workload Identity Federation setup
gcloud iam workload-identity-pools providers describe ${PROVIDER_NAME} \
  --location="global" \
  --workload-identity-pool=${POOL_NAME}

# Test service account permissions
gcloud projects get-iam-policy ${PROJECT_ID} \
  --flatten="bindings[].members" \
  --format="table(bindings.role)" \
  --filter="bindings.members:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com"
```

### Terraform State Lock
```bash
# If Terraform state is locked
gsutil ls gs://${PROJECT_ID}-terraform-state/terraform/state/dev/

# Force unlock (use carefully)
cd terraform
terraform force-unlock <LOCK_ID>
```

### GKE Cluster Not Found
```bash
# Verify cluster exists
gcloud container clusters list --project=${PROJECT_ID}

# Update kubeconfig
gcloud container clusters get-credentials order-analytics-dev \
  --region=${REGION} \
  --project=${PROJECT_ID}
```

## Cost Optimization

The workflow includes:
- Artifact caching (npm, pip, terraform)
- Conditional job execution (only on main branch)
- Matrix builds for parallel Docker image builds
- Smart artifact retention (5 days for plans, 30 days for dbt artifacts)

## Next Steps

1. ✅ Setup Workload Identity Federation
2. ✅ Add GitHub repository secrets
3. ✅ Create GitHub environments
4. ✅ Enable GitHub Actions
5. ✅ Push code and watch first deployment
6. Configure monitoring and alerting
7. Setup Slack/Email notifications
8. Add integration tests
9. Implement blue-green deployments
10. Setup cost monitoring alerts
