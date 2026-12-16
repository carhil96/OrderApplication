CREATE DATABASE IF NOT EXISTS default;

CREATE TABLE IF NOT EXISTS default.orders_legacy (
    id UInt64,
    customer String,
    amount Float64,
    status String,
    created_at DateTime
) ENGINE = MergeTree()
ORDER BY (id, created_at)
SETTINGS non_replicated_deduplication_window = 10000;

CREATE TABLE IF NOT EXISTS default.customer_versions (
    id UInt64,
    name String,
    version UInt64,
    is_deleted UInt8
) ENGINE = MergeTree()
ORDER BY (id, version);

CREATE TABLE IF NOT EXISTS default.order_versions (
    id UInt64,
    customer_id UInt64,
    amount Decimal(19, 4),
    status String,
    created_at DateTime64(3, 'UTC'),
    status_order DateTime64(3, 'UTC'),
    version UInt64,
    is_deleted UInt8 DEFAULT 0
) ENGINE = MergeTree()
ORDER BY (id, version);

CREATE VIEW IF NOT EXISTS default.customers_current AS
SELECT id, tupleElement(state, 1) AS name, tupleElement(state, 2) AS version
FROM (
    SELECT id, argMax(tuple(name, version, is_deleted), version) AS state
    FROM default.customer_versions GROUP BY id
)
WHERE tupleElement(state, 3) = 0;

CREATE VIEW IF NOT EXISTS default.orders_current AS
SELECT latest.id, c.name AS customer, latest.amount, latest.status,
       latest.created_at, latest.status_order
FROM (
    SELECT id,
           tupleElement(state, 1) AS customer_id,
           tupleElement(state, 2) AS amount,
           tupleElement(state, 3) AS status,
           tupleElement(state, 4) AS created_at,
           tupleElement(state, 5) AS status_order,
           tupleElement(state, 6) AS is_deleted
    FROM (
        SELECT id,
               argMax(tuple(customer_id, amount, status, created_at, status_order, is_deleted), version) AS state
        FROM default.order_versions GROUP BY id
    )
    WHERE tupleElement(state, 6) = 0
) AS latest
INNER JOIN default.customers_current c ON c.id = latest.customer_id;

CREATE VIEW IF NOT EXISTS default.orders AS SELECT id, customer, amount, status, created_at
FROM default.orders_current;
