{{
  config(
    materialized='incremental',
    unique_key='order_id',
    partition_by={
      "field": "created_at",
      "data_type": "timestamp",
      "granularity": "day"
    },
    cluster_by=["customer_id", "status"],
    tags=["staging", "orders"]
  )
}}

WITH source AS (
  SELECT *
  FROM {{ source('raw', 'orders') }}
  
  {% if is_incremental() %}
    WHERE created_at > (SELECT MAX(created_at) FROM {{ this }})
  {% endif %}
),

cleaned AS (
  SELECT
    order_id,
    customer_id,
    CAST(total_amount AS NUMERIC) AS total_amount,
    UPPER(TRIM(status)) AS status,
    TIMESTAMP(created_at) AS created_at,
    TIMESTAMP(updated_at) AS updated_at,
    JSON_VALUE(metadata, '$.payment_method') AS payment_method,
    JSON_VALUE(metadata, '$.shipping_address.country') AS shipping_country,
    JSON_VALUE(metadata, '$.shipping_address.state') AS shipping_state,
    JSON_VALUE(metadata, '$.shipping_address.city') AS shipping_city,
    JSON_VALUE(metadata, '$.customer.tier') AS customer_tier,
    JSON_VALUE(metadata, '$.source') AS order_source,
    metadata,
    DATE(created_at) AS partition_date
  FROM source
  WHERE order_id IS NOT NULL
    AND customer_id IS NOT NULL
    AND total_amount > 0
    AND status IN ('PENDING', 'CONFIRMED', 'SHIPPED', 'DELIVERED', 'CANCELLED')
)

SELECT * FROM cleaned
