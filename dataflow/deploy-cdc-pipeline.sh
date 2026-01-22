#!/bin/bash
# Deploy CDC to BigQuery Dataflow pipeline

set -e

PROJECT_ID="order-analytics-platform"
REGION="asia-south1"
TEMP_LOCATION="gs://order-analytics-platform-dataflow-temp-dev/temp"
STAGING_LOCATION="gs://order-analytics-platform-dataflow-temp-dev/staging"
JOB_NAME="cdc-to-bigquery-$(date +%Y%m%d-%H%M%S)"

echo "Deploying CDC to BigQuery Dataflow pipeline..."

python cdc_to_bigquery.py \
    --runner DataflowRunner \
    --project ${PROJECT_ID} \
    --region ${REGION} \
    --temp_location ${TEMP_LOCATION} \
    --staging_location ${STAGING_LOCATION} \
    --job_name ${JOB_NAME} \
    --streaming \
    --requirements_file requirements.txt \
    --save_main_session \
    --max_num_workers 5 \
    --autoscaling_algorithm THROUGHPUT_BASED \
    --enable_streaming_engine

echo "Dataflow job ${JOB_NAME} deployed successfully!"
echo "Monitor at: https://console.cloud.google.com/dataflow/jobs/${REGION}/${JOB_NAME}?project=${PROJECT_ID}"
