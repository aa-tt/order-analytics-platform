{{
  config(
    materialized='incremental',
    unique_key='revenue_date',
    partition_by={
      "field": "revenue_date",
      "data_type": "date",
      "granularity": "day"
    },
    tags=["aggregates", "metrics"]
  )
}}

SELECT
  DATE(created_at) AS revenue_date,
  
  -- Order Metrics
  COUNT(DISTINCT order_id) AS total_orders,
  COUNT(DISTINCT customer_id) AS unique_customers,
  
  -- Revenue Metrics
  SUM(total_amount) AS total_revenue,
  AVG(total_amount) AS avg_order_value,
  MIN(total_amount) AS min_order_value,
  MAX(total_amount) AS max_order_value,
  APPROX_QUANTILES(total_amount, 100)[OFFSET(50)] AS median_order_value,
  APPROX_QUANTILES(total_amount, 100)[OFFSET(95)] AS p95_order_value,
  
  -- Status Breakdown
  COUNTIF(status = 'PENDING') AS pending_orders,
  COUNTIF(status = 'CONFIRMED') AS confirmed_orders,
  COUNTIF(status = 'SHIPPED') AS shipped_orders,
  COUNTIF(status = 'DELIVERED') AS delivered_orders,
  COUNTIF(status = 'CANCELLED') AS cancelled_orders,
  
  -- Conversion Rates
  SAFE_DIVIDE(COUNTIF(status = 'DELIVERED'), COUNT(*)) AS completion_rate,
  SAFE_DIVIDE(COUNTIF(status = 'CANCELLED'), COUNT(*)) AS cancellation_rate,
  
  -- Payment Method Breakdown
  COUNTIF(payment_method = 'CREDIT_CARD') AS cc_orders,
  COUNTIF(payment_method = 'DEBIT_CARD') AS dc_orders,
  COUNTIF(payment_method = 'PAYPAL') AS paypal_orders,
  COUNTIF(payment_method = 'BANK_TRANSFER') AS bank_orders,
  
  -- Customer Tier Breakdown
  COUNTIF(customer_tier = 'PREMIUM') AS premium_orders,
  COUNTIF(customer_tier = 'STANDARD') AS standard_orders,
  COUNTIF(customer_tier = 'BASIC') AS basic_orders,
  
  -- Cumulative Metrics
  SUM(SUM(total_amount)) OVER (ORDER BY DATE(created_at)) AS cumulative_revenue,
  SUM(COUNT(*)) OVER (ORDER BY DATE(created_at)) AS cumulative_orders

FROM {{ ref('stg_orders') }}

{% if is_incremental() %}
  WHERE DATE(created_at) > (SELECT MAX(revenue_date) FROM {{ this }})
{% endif %}

GROUP BY revenue_date
ORDER BY revenue_date DESC
