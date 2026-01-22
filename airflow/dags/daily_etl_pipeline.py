"""
Daily ETL Pipeline for Order Analytics Platform
Orchestrates data ingestion, transformation, and quality checks
"""
from airflow import DAG
from airflow.providers.google.cloud.operators.bigquery import (
    BigQueryInsertJobOperator,
    BigQueryCheckOperator
)
from airflow.providers.google.cloud.transfers.gcs_to_bigquery import GCSToBigQueryOperator
from airflow.operators.python import PythonOperator
from airflow.operators.bash import BashOperator
from airflow.utils.task_group import TaskGroup
from datetime import datetime, timedelta
import pendulum

# Default arguments
default_args = {
    'owner': 'data-team',
    'depends_on_past': False,
    'email': ['data-alerts@company.com'],
    'email_on_failure': True,
    'email_on_retry': False,
    'retries': 2,
    'retry_delay': timedelta(minutes=5),
    'sla': timedelta(hours=2),
}

# DAG definition
with DAG(
    dag_id='daily_etl_pipeline',
    default_args=default_args,
    description='Daily ETL: GCS → BigQuery → dbt transformations',
    schedule_interval='0 2 * * *',  # 2 AM daily
    start_date=pendulum.datetime(2026, 1, 1, tz="UTC"),
    catchup=False,
    max_active_runs=1,
    tags=['etl', 'daily', 'bigquery', 'dbt', 'production'],
) as dag:
    
    # Task Group: Data Ingestion
    with TaskGroup('data_ingestion') as ingestion_group:
        
        # Load incremental orders from GCS
        load_orders = GCSToBigQueryOperator(
            task_id='load_orders_from_gcs',
            bucket='order-data-lake-{{ var.value.env }}',
            source_objects=['raw/orders/{{ ds }}/*.parquet'],
            destination_project_dataset_table='{{ var.value.project_id }}.raw_{{ var.value.env }}.orders',
            source_format='PARQUET',
            write_disposition='WRITE_APPEND',
            time_partitioning={
                'type': 'DAY',
                'field': 'created_at',
            },
            cluster_fields=['customer_id', 'status'],
            schema_update_options=['ALLOW_FIELD_ADDITION'],
        )
        
        # Load payments data
        load_payments = GCSToBigQueryOperator(
            task_id='load_payments_from_gcs',
            bucket='order-data-lake-{{ var.value.env }}',
            source_objects=['raw/payments/{{ ds }}/*.parquet'],
            destination_project_dataset_table='{{ var.value.project_id }}.raw_{{ var.value.env }}.payments',
            source_format='PARQUET',
            write_disposition='WRITE_APPEND',
            time_partitioning={
                'type': 'DAY',
                'field': 'payment_date',
            },
            cluster_fields=['order_id', 'payment_status'],
        )
        
        [load_orders, load_payments]
    
    # Task Group: Data Quality Checks
    with TaskGroup('data_quality') as quality_group:
        
        # Check for null values in critical fields
        check_nulls = BigQueryCheckOperator(
            task_id='check_critical_nulls',
            sql="""
                SELECT COUNT(*) = 0
                FROM `{{ var.value.project_id }}.raw_{{ var.value.env }}.orders`
                WHERE DATE(created_at) = '{{ ds }}'
                  AND (order_id IS NULL 
                       OR customer_id IS NULL 
                       OR total_amount IS NULL 
                       OR status IS NULL)
            """,
            use_legacy_sql=False,
        )
        
        # Check for duplicate orders
        check_duplicates = BigQueryCheckOperator(
            task_id='check_duplicates',
            sql="""
                SELECT COUNT(*) = 0
                FROM (
                    SELECT order_id, COUNT(*) as cnt
                    FROM `{{ var.value.project_id }}.raw_{{ var.value.env }}.orders`
                    WHERE DATE(created_at) = '{{ ds }}'
                    GROUP BY order_id
                    HAVING cnt > 1
                )
            """,
            use_legacy_sql=False,
        )
        
        # Check for valid status values
        check_status = BigQueryCheckOperator(
            task_id='check_valid_status',
            sql="""
                SELECT COUNT(*) = 0
                FROM `{{ var.value.project_id }}.raw_{{ var.value.env }}.orders`
                WHERE DATE(created_at) = '{{ ds }}'
                  AND status NOT IN ('PENDING', 'CONFIRMED', 'SHIPPED', 'DELIVERED', 'CANCELLED')
            """,
            use_legacy_sql=False,
        )
        
        # Check for reasonable order amounts
        check_amounts = BigQueryCheckOperator(
            task_id='check_order_amounts',
            sql="""
                SELECT COUNT(*) = 0
                FROM `{{ var.value.project_id }}.raw_{{ var.value.env }}.orders`
                WHERE DATE(created_at) = '{{ ds }}'
                  AND (total_amount < 0 OR total_amount > 100000)
            """,
            use_legacy_sql=False,
        )
        
        [check_nulls, check_duplicates, check_status, check_amounts]
    
    # Task Group: dbt Transformations
    with TaskGroup('dbt_transformations') as dbt_group:
        
        # Run staging models
        dbt_staging = BashOperator(
            task_id='dbt_run_staging',
            bash_command="""
                cd /home/airflow/gcs/dags/dbt && \
                dbt run --select tag:staging --target {{ var.value.env }}
            """,
        )
        
        # Run marts models
        dbt_marts = BashOperator(
            task_id='dbt_run_marts',
            bash_command="""
                cd /home/airflow/gcs/dags/dbt && \
                dbt run --select tag:marts --target {{ var.value.env }}
            """,
        )
        
        # Run aggregate models
        dbt_aggregates = BashOperator(
            task_id='dbt_run_aggregates',
            bash_command="""
                cd /home/airflow/gcs/dags/dbt && \
                dbt run --select tag:aggregates --target {{ var.value.env }}
            """,
        )
        
        # Run dbt tests
        dbt_test = BashOperator(
            task_id='dbt_test',
            bash_command="""
                cd /home/airflow/gcs/dags/dbt && \
                dbt test --target {{ var.value.env }}
            """,
        )
        
        dbt_staging >> dbt_marts >> dbt_aggregates >> dbt_test
    
    # Refresh materialized views
    refresh_materialized_views = BigQueryInsertJobOperator(
        task_id='refresh_materialized_views',
        configuration={
            "query": {
                "query": """
                    -- Refresh order analytics materialized view
                    CALL `{{ var.value.project_id }}.prod_{{ var.value.env }}.refresh_mv_order_analytics`();
                """,
                "useLegacySql": False,
            }
        },
    )
    
    # Update metrics table
    update_metrics = BigQueryInsertJobOperator(
        task_id='update_metrics_table',
        configuration={
            "query": {
                "query": """
                    MERGE `{{ var.value.project_id }}.prod_{{ var.value.env }}.metrics_summary` T
                    USING (
                        SELECT 
                            '{{ ds }}' as metric_date,
                            'daily_revenue' as metric_name,
                            total_revenue as metric_value,
                            CURRENT_TIMESTAMP() as updated_at
                        FROM `{{ var.value.project_id }}.prod_{{ var.value.env }}.agg_daily_revenue`
                        WHERE revenue_date = '{{ ds }}'
                    ) S
                    ON T.metric_date = S.metric_date AND T.metric_name = S.metric_name
                    WHEN MATCHED THEN
                        UPDATE SET metric_value = S.metric_value, updated_at = S.updated_at
                    WHEN NOT MATCHED THEN
                        INSERT (metric_date, metric_name, metric_value, updated_at)
                        VALUES (S.metric_date, S.metric_name, S.metric_value, S.updated_at)
                """,
                "useLegacySql": False,
            }
        },
    )
    
    # Send success notification
    def send_success_notification(**context):
        """Send success notification to Slack/Email"""
        execution_date = context['ds']
        dag_id = context['dag'].dag_id
        print(f"✅ Pipeline {dag_id} completed successfully for {execution_date}")
        # Add Slack webhook or email logic here
    
    notify_success = PythonOperator(
        task_id='notify_success',
        python_callable=send_success_notification,
    )
    
    # Define task dependencies
    ingestion_group >> quality_group >> dbt_group >> [refresh_materialized_views, update_metrics] >> notify_success
