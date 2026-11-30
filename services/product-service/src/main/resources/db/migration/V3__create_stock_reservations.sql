-- One reservation per order. order_id is the primary key, so a retried reserve call cannot hold stock twice.
-- A RELEASED row with no lines blocks a reserve call that arrives after the order was already released.
CREATE TABLE stock_reservations (
    order_id UUID PRIMARY KEY,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    released_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT ck_stock_reservations_status CHECK (status IN ('RESERVED', 'RELEASED'))
);

CREATE TABLE stock_reservation_lines (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    product_id UUID NOT NULL,
    sku VARCHAR(64) NOT NULL,
    quantity INTEGER NOT NULL,
    unit_price NUMERIC(14, 2) NOT NULL,
    CONSTRAINT fk_stock_reservation_lines_order_id FOREIGN KEY (order_id) REFERENCES stock_reservations (order_id),
    CONSTRAINT fk_stock_reservation_lines_product_id FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT uk_stock_reservation_lines_order_product UNIQUE (order_id, product_id),
    CONSTRAINT ck_stock_reservation_lines_quantity_positive CHECK (quantity > 0)
);
