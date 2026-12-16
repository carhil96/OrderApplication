-- ClickHouse migration for existing volumes; apply after backing up/checking order_versions.
ALTER TABLE default.order_versions
    ADD COLUMN IF NOT EXISTS is_deleted UInt8 DEFAULT 0;

ALTER TABLE default.order_versions
    MODIFY COLUMN amount Decimal(19, 4);

CREATE OR REPLACE VIEW default.orders_current AS
SELECT latest.id, c.name AS customer, latest.amount, latest.status,
       latest.created_at, latest.status_order
FROM (
    SELECT id,
           tupleElement(state, 1) AS customer_id,
           tupleElement(state, 2) AS amount,
           tupleElement(state, 3) AS status,
           tupleElement(state, 4) AS created_at,
           tupleElement(state, 5) AS status_order
    FROM (
        SELECT id,
               argMax(tuple(customer_id, amount, status, created_at, status_order, is_deleted), version) AS state
        FROM default.order_versions GROUP BY id
    )
    WHERE tupleElement(state, 6) = 0
) AS latest
INNER JOIN default.customers_current c ON c.id = latest.customer_id;
