{{
  config(
    materialized='table',
    partition_by={
      "field": "order_date",
      "data_type": "date",
      "granularity": "month"
    },
    cluster_by=["customer_id", "status"],
    tags=["marts", "fact"]
  )
}}

WITH orders AS (
  SELECT * FROM {{ ref('stg_orders') }}
),

customers AS (
  SELECT * FROM {{ ref('dim_customers') }}
),

enriched AS (
  SELECT
    o.order_id,
    o.customer_id,
    c.customer_name,
    c.customer_email,
    c.customer_tier,
    c.cohort_month,
    o.total_amount,
    o.status,
    o.payment_method,
    o.shipping_country,
    o.shipping_state,
    o.shipping_city,
    o.order_source,
    DATE(o.created_at) AS order_date,
    o.created_at AS order_timestamp,
    DATE(c.first_order_date) AS customer_first_order_date,
    DATE_DIFF(DATE(o.created_at), DATE(c.first_order_date), DAY) AS days_since_first_order,
    ROW_NUMBER() OVER (PARTITION BY o.customer_id ORDER BY o.created_at) AS customer_order_sequence,
    CASE 
      WHEN ROW_NUMBER() OVER (PARTITION BY o.customer_id ORDER BY o.created_at) = 1 THEN TRUE
      ELSE FALSE
    END AS is_first_order,
    LAG(DATE(o.created_at)) OVER (PARTITION BY o.customer_id ORDER BY o.created_at) AS previous_order_date,
    DATE_DIFF(
      DATE(o.created_at), 
      LAG(DATE(o.created_at)) OVER (PARTITION BY o.customer_id ORDER BY o.created_at), 
      DAY
    ) AS days_since_previous_order
  FROM orders o
  LEFT JOIN customers c USING (customer_id)
)

SELECT * FROM enriched
