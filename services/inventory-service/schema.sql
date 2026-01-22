-- Inventory service schema
CREATE TABLE IF NOT EXISTS inventory (
    id BIGSERIAL PRIMARY KEY,
    product_id VARCHAR(255) NOT NULL UNIQUE,
    product_name VARCHAR(500) NOT NULL,
    available_quantity INTEGER NOT NULL DEFAULT 0,
    reserved_quantity INTEGER NOT NULL DEFAULT 0,
    warehouse_location VARCHAR(255),
    last_updated TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS inventory_reservations (
    id BIGSERIAL PRIMARY KEY,
    order_id VARCHAR(255) NOT NULL,
    product_id VARCHAR(255) NOT NULL,
    quantity INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    UNIQUE(order_id, product_id)
);

CREATE INDEX idx_inventory_product_id ON inventory(product_id);
CREATE INDEX idx_reservations_order_id ON inventory_reservations(order_id);
CREATE INDEX idx_reservations_status ON inventory_reservations(status);
CREATE INDEX idx_reservations_expires_at ON inventory_reservations(expires_at);

-- Insert sample inventory
INSERT INTO inventory (product_id, product_name, available_quantity, reserved_quantity, warehouse_location) VALUES
('PROD-001', 'Laptop Computer', 100, 0, 'Warehouse-A'),
('PROD-002', 'Wireless Mouse', 500, 0, 'Warehouse-B'),
('PROD-003', 'USB Keyboard', 300, 0, 'Warehouse-B'),
('PROD-004', 'Monitor 27"', 150, 0, 'Warehouse-A'),
('PROD-005', 'Headphones', 400, 0, 'Warehouse-C')
ON CONFLICT (product_id) DO NOTHING;
