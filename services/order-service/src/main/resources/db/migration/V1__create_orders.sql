CREATE TABLE customer_orders (
    id UUID PRIMARY KEY,
    customer_id VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    total_amount NUMERIC(14, 2) NOT NULL,
    idempotency_key VARCHAR(128),
    created_by_agent_id VARCHAR(64),
    cancellation_reason VARCHAR(500),
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_customer_orders_idempotency_key UNIQUE (idempotency_key)
);

CREATE INDEX idx_customer_orders_customer_id ON customer_orders (customer_id);

CREATE TABLE order_lines (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    sku VARCHAR(64) NOT NULL,
    quantity INTEGER NOT NULL,
    unit_price NUMERIC(14, 2) NOT NULL,
    line_total NUMERIC(14, 2) NOT NULL,
    CONSTRAINT fk_order_lines_order_id FOREIGN KEY (order_id) REFERENCES customer_orders (id)
);
