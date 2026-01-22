-- CDC Setup for PostgreSQL to BigQuery
-- This script sets up logical replication for Debezium CDC

-- Enable logical replication (requires superuser or rds_superuser)
-- For Cloud SQL, this is already enabled with cloudsql.logical_decoding flag

-- Create dedicated CDC user
CREATE USER debezium WITH REPLICATION PASSWORD 'CHANGE_ME_IN_PRODUCTION';

-- Grant necessary permissions
GRANT SELECT ON ALL TABLES IN SCHEMA public TO debezium;
GRANT USAGE ON SCHEMA public TO debezium;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO debezium;

-- Create publication for Debezium
CREATE PUBLICATION debezium_publication FOR TABLE 
    payments,
    inventory,
    inventory_reservations,
    orders,
    shipments;

-- Create replication slot
SELECT pg_create_logical_replication_slot('debezium_slot', 'pgoutput');

-- Verify setup
SELECT * FROM pg_publication WHERE pubname = 'debezium_publication';
SELECT * FROM pg_replication_slots WHERE slot_name = 'debezium_slot';

-- Monitor replication lag
-- SELECT * FROM pg_stat_replication;

-- Grant service accounts access
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO "payment-service";
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO "inventory-service";
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO "order-service";
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO "payment-service";
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO "inventory-service";
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO "order-service";

-- Create service users if they don't exist
CREATE USER "payment-service" WITH PASSWORD 'CHANGE_ME';
CREATE USER "inventory-service" WITH PASSWORD 'CHANGE_ME';
CREATE USER "order-service" WITH PASSWORD 'CHANGE_ME';
