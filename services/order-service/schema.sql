-- Order Service Schema
CREATE TABLE IF NOT EXISTS orders (
    id BIGSERIAL PRIMARY KEY,
    order_id VARCHAR(50) UNIQUE NOT NULL,
    customer_id VARCHAR(100) NOT NULL,
    customer_email VARCHAR(255) NOT NULL,
    product_id VARCHAR(100) NOT NULL,
    product_name VARCHAR(255) NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price DECIMAL(10, 2) NOT NULL CHECK (unit_price > 0),
    total_amount DECIMAL(10, 2) NOT NULL CHECK (total_amount > 0),
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    shipping_address TEXT NOT NULL,
    payment_id VARCHAR(100),
    reservation_id VARCHAR(100),
    shipment_id VARCHAR(100),
    correlation_id VARCHAR(255) UNIQUE NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexes for performance
CREATE INDEX IF NOT EXISTS idx_orders_customer_id ON orders(customer_id);
CREATE INDEX IF NOT EXISTS idx_orders_order_id ON orders(order_id);
CREATE INDEX IF NOT EXISTS idx_orders_correlation_id ON orders(correlation_id);
CREATE INDEX IF NOT EXISTS idx_orders_status ON orders(status);
CREATE INDEX IF NOT EXISTS idx_orders_created_at ON orders(created_at DESC);

-- Composite index for customer queries
CREATE INDEX IF NOT EXISTS idx_orders_customer_created ON orders(customer_id, created_at DESC);

-- Sample data for testing
INSERT INTO orders (order_id, customer_id, customer_email, product_id, product_name, quantity, unit_price, total_amount, status, shipping_address, correlation_id)
VALUES 
    ('ORD-SAMPLE-01', 'CUST-001', 'customer1@example.com', 'PROD-101', 'Laptop', 1, 999.99, 999.99, 'PENDING', '123 Main St, City', 'corr-' || gen_random_uuid()),
    ('ORD-SAMPLE-02', 'CUST-001', 'customer1@example.com', 'PROD-102', 'Mouse', 2, 29.99, 59.98, 'CONFIRMED', '123 Main St, City', 'corr-' || gen_random_uuid()),
    ('ORD-SAMPLE-03', 'CUST-002', 'customer2@example.com', 'PROD-103', 'Keyboard', 1, 79.99, 79.99, 'SHIPPED', '456 Oak Ave, Town', 'corr-' || gen_random_uuid())
ON CONFLICT (order_id) DO NOTHING;

-- Grant permissions
GRANT SELECT, INSERT, UPDATE, DELETE ON orders TO "order-service";
GRANT USAGE, SELECT ON SEQUENCE orders_id_seq TO "order-service";
