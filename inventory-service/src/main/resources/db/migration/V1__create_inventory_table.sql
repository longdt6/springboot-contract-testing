CREATE TABLE inventory_items (
    id                 BIGSERIAL PRIMARY KEY,
    sku                VARCHAR(64)    NOT NULL UNIQUE,
    display_name       VARCHAR(255)   NOT NULL,
    available_quantity INTEGER        NOT NULL CHECK (available_quantity >= 0),
    base_price         NUMERIC(12, 2) NOT NULL CHECK (base_price >= 0),
    currency           VARCHAR(8)     NOT NULL DEFAULT 'USD',
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

INSERT INTO inventory_items (sku, display_name, available_quantity, base_price, currency)
VALUES
    ('SKU-100', 'Mechanical Keyboard Pro', 42, 149.99, 'USD'),
    ('SKU-200', 'Ergonomic Wireless Mouse', 18, 79.50, 'USD');
