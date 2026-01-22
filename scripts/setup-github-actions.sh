#!/bin/bash
# setup-github-actions.sh
# Script to automate GitHub Actions setup for GCP deployment

set -e

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

echo -e "${GREEN}================================================${NC}"
echo -e "${GREEN}   GitHub Actions Setup for GCP Deployment${NC}"
echo -e "${GREEN}================================================${NC}"
echo ""

# Get inputs
read -p "Enter your GCP Project ID [order-analytics-platform]: " PROJECT_ID
PROJECT_ID=${PROJECT_ID:-order-analytics-platform}

read -p "Enter your GitHub username/organization: " GITHUB_ORG
if [ -z "$GITHUB_ORG" ]; then
    echo -e "${RED}❌ GitHub username/organization is required${NC}"
    exit 1
fi

read -p "Enter your GitHub repository name [order-analytics-platform]: " GITHUB_REPO
GITHUB_REPO=${GITHUB_REPO:-order-analytics-platform}

read -p "Enter GCP region [asia-south1]: " REGION
REGION=${REGION:-asia-south1}

echo ""
echo -e "${YELLOW}Configuration:${NC}"
echo "  Project ID: $PROJECT_ID"
echo "  GitHub: $GITHUB_ORG/$GITHUB_REPO"
echo "  Region: $REGION"
echo ""
read -p "Continue? (y/n) " -n 1 -r
echo
if [[ ! $REPLY =~ ^[Yy]$ ]]; then
    exit 1
fi

# Set variables
POOL_NAME="github-actions-pool"
PROVIDER_NAME="github-actions-provider"
SA_NAME="github-actions-sa"

echo ""
echo -e "${GREEN}🔧 Step 1: Creating Service Account...${NC}"
gcloud iam service-accounts create ${SA_NAME} \
  --display-name="GitHub Actions Service Account" \
  --project=${PROJECT_ID} || echo "Service account may already exist"

echo ""
echo -e "${GREEN}🔑 Step 2: Granting IAM Roles...${NC}"

ROLES=(
    "roles/editor"
    "roles/container.admin"
    "roles/iam.serviceAccountUser"
    "roles/composer.admin"
    "roles/storage.admin"
    "roles/bigquery.admin"
    "roles/compute.admin"
    "roles/artifactregistry.writer"
)

for ROLE in "${ROLES[@]}"; do
    echo "  Granting ${ROLE}..."
    gcloud projects add-iam-policy-binding ${PROJECT_ID} \
      --member="serviceAccount:${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com" \
      --role="${ROLE}" \
      --quiet > /dev/null
done

echo ""
echo -e "${GREEN}🏊 Step 3: Creating Workload Identity Pool...${NC}"
gcloud iam workload-identity-pools create ${POOL_NAME} \
  --location="global" \
  --display-name="GitHub Actions Pool" \
  --project=${PROJECT_ID} || echo "Pool may already exist"

echo ""
echo -e "${GREEN}🔌 Step 4: Creating Workload Identity Provider...${NC}"
gcloud iam workload-identity-pools providers create-oidc ${PROVIDER_NAME} \
  --location="global" \
  --workload-identity-pool=${POOL_NAME} \
  --display-name="GitHub Actions Provider" \
  --attribute-mapping="google.subject=assertion.sub,attribute.actor=assertion.actor,attribute.repository=assertion.repository,attribute.repository_owner=assertion.repository_owner" \
  --issuer-uri="https://token.actions.githubusercontent.com" \
  --project=${PROJECT_ID} || echo "Provider may already exist"

echo ""
echo -e "${GREEN}🤝 Step 5: Binding Service Account to Workload Identity...${NC}"

# Get project number
PROJECT_NUMBER=$(gcloud projects describe ${PROJECT_ID} --format='value(projectNumber)')

gcloud iam service-accounts add-iam-policy-binding \
  ${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com \
  --role="roles/iam.workloadIdentityUser" \
  --member="principalSet://iam.googleapis.com/projects/${PROJECT_NUMBER}/locations/global/workloadIdentityPools/${POOL_NAME}/attribute.repository/${GITHUB_ORG}/${GITHUB_REPO}" \
  --project=${PROJECT_ID}

echo ""
echo -e "${GREEN}✅ Setup Complete!${NC}"
echo ""
echo -e "${YELLOW}================================================${NC}"
echo -e "${YELLOW}   Add these secrets to GitHub Repository${NC}"
echo -e "${YELLOW}================================================${NC}"
echo ""
echo "Go to: https://github.com/${GITHUB_ORG}/${GITHUB_REPO}/settings/secrets/actions"
echo ""

# Get WIF Provider name
WIF_PROVIDER=$(gcloud iam workload-identity-pools providers describe ${PROVIDER_NAME} \
  --location="global" \
  --workload-identity-pool=${POOL_NAME} \
  --format="value(name)" \
  --project=${PROJECT_ID})

echo -e "${GREEN}Secret Name:${NC} WIF_PROVIDER"
echo -e "${GREEN}Value:${NC}"
echo "${WIF_PROVIDER}"
echo ""

echo -e "${GREEN}Secret Name:${NC} WIF_SERVICE_ACCOUNT"
echo -e "${GREEN}Value:${NC}"
echo "${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com"
echo ""

echo -e "${GREEN}Secret Name:${NC} API_BASE_URL"
echo -e "${GREEN}Value:${NC}"
echo "https://api.order-analytics-dev.example.com  # Update with your actual API URL"
echo ""

echo -e "${YELLOW}================================================${NC}"
echo -e "${YELLOW}   Alternative: Service Account Key Method${NC}"
echo -e "${YELLOW}================================================${NC}"
echo ""
read -p "Do you want to create a service account key instead? (less secure) (y/n) " -n 1 -r
echo
if [[ $REPLY =~ ^[Yy]$ ]]; then
    echo ""
    echo -e "${YELLOW}⚠️  Creating service account key (store securely)...${NC}"
    
    KEY_FILE="github-actions-key.json"
    gcloud iam service-accounts keys create ${KEY_FILE} \
      --iam-account=${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com
    
    echo ""
    echo -e "${GREEN}✅ Key created: ${KEY_FILE}${NC}"
    echo ""
    echo -e "${YELLOW}Add this as GitHub Secret:${NC}"
    echo -e "${GREEN}Secret Name:${NC} GCP_SA_KEY"
    echo -e "${GREEN}Value:${NC}"
    cat ${KEY_FILE} | base64
    echo ""
    echo -e "${RED}⚠️  IMPORTANT: Delete ${KEY_FILE} after adding to GitHub!${NC}"
    echo -e "${RED}    rm ${KEY_FILE}${NC}"
fi

echo ""
echo -e "${YELLOW}================================================${NC}"
echo -e "${YELLOW}   Next Steps${NC}"
echo -e "${YELLOW}================================================${NC}"
echo ""
echo "1. Add the secrets shown above to GitHub repository"
echo "2. Create GitHub environments: dev, staging, prod"
echo "3. Configure environment protection rules"
echo "4. Push to main branch to trigger first deployment"
echo "5. Monitor deployment: https://github.com/${GITHUB_ORG}/${GITHUB_REPO}/actions"
echo ""
echo -e "${GREEN}📚 Documentation: docs/GITHUB_ACTIONS_SETUP.md${NC}"
echo ""

# Save configuration
cat > .github-actions-config.env <<EOF
# GitHub Actions Configuration
# Generated on $(date)

PROJECT_ID=${PROJECT_ID}
PROJECT_NUMBER=${PROJECT_NUMBER}
REGION=${REGION}
GITHUB_ORG=${GITHUB_ORG}
GITHUB_REPO=${GITHUB_REPO}
POOL_NAME=${POOL_NAME}
PROVIDER_NAME=${PROVIDER_NAME}
SA_NAME=${SA_NAME}
SA_EMAIL=${SA_NAME}@${PROJECT_ID}.iam.gserviceaccount.com
WIF_PROVIDER=${WIF_PROVIDER}
EOF

echo -e "${GREEN}✅ Configuration saved to .github-actions-config.env${NC}"
