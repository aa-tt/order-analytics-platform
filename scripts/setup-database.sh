#!/bin/bash
# Initialize Cloud SQL database with schemas and CDC setup

set -e

PROJECT_ID="order-analytics-platform"
INSTANCE_NAME="order-db-dev"
DB_NAME="orders"
REGION="asia-south1"

echo "====================================="
echo "Initializing Cloud SQL Database"
echo "====================================="

# Enable Cloud SQL Admin API
echo "Enabling Cloud SQL Admin API..."
gcloud services enable sqladmin.googleapis.com --project=${PROJECT_ID}

# Wait for Cloud SQL instance to be ready
echo "Waiting for Cloud SQL instance to be ready..."
gcloud sql instances describe ${INSTANCE_NAME} --project=${PROJECT_ID}

# Create database if it doesn't exist
echo "Creating database..."
gcloud sql databases create ${DB_NAME} \
    --instance=${INSTANCE_NAME} \
    --project=${PROJECT_ID} || echo "Database already exists"

# Enable logical replication (required for CDC)
echo "Enabling logical replication..."
gcloud sql instances patch ${INSTANCE_NAME} \
    --database-flags=cloudsql.logical_decoding=on \
    --project=${PROJECT_ID}

echo "Waiting for instance to be ready after flag update..."
sleep 30

# Get Cloud SQL Proxy
echo "Downloading Cloud SQL Proxy..."
if [ ! -f ./cloud-sql-proxy ]; then
    curl -o cloud-sql-proxy https://storage.googleapis.com/cloud-sql-connectors/cloud-sql-proxy/v2.8.0/cloud-sql-proxy.darwin.arm64
    chmod +x cloud-sql-proxy
fi

# Start Cloud SQL Proxy in background
echo "Starting Cloud SQL Proxy..."
./cloud-sql-proxy ${PROJECT_ID}:${REGION}:${INSTANCE_NAME} &
PROXY_PID=$!
sleep 5

# Execute schema files
echo "Initializing database schemas..."

export PGPASSWORD="CHANGE_ME_IN_PRODUCTION"

# Payment service schema
psql -h 127.0.0.1 -U postgres -d ${DB_NAME} -f services/payment-service/schema.sql

# Inventory service schema
psql -h 127.0.0.1 -U postgres -d ${DB_NAME} -f services/inventory-service/schema.sql

# CDC setup
psql -h 127.0.0.1 -U postgres -d ${DB_NAME} -f services/cdc-setup.sql

echo "Database initialization complete!"

# Stop Cloud SQL Proxy
kill $PROXY_PID

echo "====================================="
echo "Database Setup Complete"
echo "====================================="
echo ""
echo "Connection details:"
echo "Instance: ${PROJECT_ID}:${REGION}:${INSTANCE_NAME}"
echo "Database: ${DB_NAME}"
echo ""
echo "To connect manually:"
echo "./cloud-sql-proxy ${PROJECT_ID}:${REGION}:${INSTANCE_NAME} &"
echo "psql -h 127.0.0.1 -U postgres -d ${DB_NAME}"
