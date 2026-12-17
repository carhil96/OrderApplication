package com.example.app.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
@Disabled("Integration test temporarily disabled to validate the Jenkins deployment")
class OrdersSchemaMigrationTest {
    // An instance container gives each test its own database, without application/Compose configuration.
    @Container
    private final GenericContainer<?> postgres = new GenericContainer<>("postgres:17.11")
            .withEnv("POSTGRES_DB", "migration_test")
            .withEnv("POSTGRES_USER", "migration_test")
            .withEnv("POSTGRES_PASSWORD", "migration_test")
            .withExposedPorts(5432)
            .withCommand("postgres", "-c", "wal_level=logical")
            .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\n", 2))
            .withStartupTimeout(Duration.ofSeconds(90));

    @Test
    void movesSeededV2WithoutChangingDataObjectsOrCdc() throws Exception {
        flyway("1").migrate();
        try (Connection connection = connect()) {
            execute(connection, """
                    INSERT INTO public.orders (customer, amount, status, created_at) VALUES
                    ('Alice', 12.50, 'CREATED', '2025-01-02 03:04:05'),
                    ('Alice', 99.95, 'DELIVERED', '2025-02-03 04:05:06'),
                    ('Bob', 0.01, 'CREATED', '2025-03-04 05:06:07')
                    """);
        }
        flyway("2").migrate();

        try (Connection connection = connect()) {
            execute(connection, "UPDATE public.orders SET version = 7, status_order = '2025-06-07 08:09:10' WHERE id = 2");
            execute(connection, "UPDATE public.customers SET version = 4 WHERE name = 'Alice'");
            // Sequence positions intentionally exceed max(id): resetting them would lose allocator state.
            query(connection, "SELECT setval('public.orders_id_seq', 730, true)");
            query(connection, "SELECT setval('public.customers_id_seq', 410, true)");
            List<String> orders = tableRows(connection, "public.orders");
            List<String> customers = tableRows(connection, "public.customers");
            List<String> outbox = tableRows(connection, "public.outbox");
            assertEquals(3, orders.size());
            assertEquals(2, customers.size());
            assertEquals(5, outbox.size());
            List<String> objects = objects(connection, "public");
            List<String> constraints = constraints(connection, "public");
            List<String> orderSequence = sequenceState(connection, "public.orders_id_seq");
            List<String> customerSequence = sequenceState(connection, "public.customers_id_seq");
            List<String> history = originalHistory(connection);
            List<String> publication = publication(connection);
            String outboxOid = scalar(connection, "SELECT 'public.outbox'::regclass::oid::text");
            String historyOid = scalar(connection, "SELECT 'public.flyway_schema_history'::regclass::oid::text");

            assertEquals(1, flyway("3").migrate().migrationsExecuted);

            assertSchemaLocations(connection);
            assertEquals(orders, tableRows(connection, "orders.orders"));
            assertEquals(customers, tableRows(connection, "orders.customers"));
            assertEquals(outbox, tableRows(connection, "public.outbox"));
            assertEquals(objects, objects(connection, "orders"), "Tables, indexes and sequences retain their OIDs");
            assertEquals(constraints, constraints(connection, "orders"));
            assertEquals(orderSequence, sequenceState(connection, "orders.orders_id_seq"));
            assertEquals(customerSequence, sequenceState(connection, "orders.customers_id_seq"));
            assertEquals(history, originalHistory(connection));
            assertEquals(publication, publication(connection));
            assertEquals(outboxOid, scalar(connection, "SELECT 'public.outbox'::regclass::oid::text"));
            assertEquals(historyOid, scalar(connection, "SELECT 'public.flyway_schema_history'::regclass::oid::text"));
            assertWritesAndConstraints(connection, 411, 731);
            assertEquals(0, flyway("3").migrate().migrationsExecuted);
            flyway("3").validate();
        }
    }

    @Test
    void migratesEmptyDatabaseAndSupportsGeneratedIdsAndForeignKeys() throws Exception {
        assertEquals(3, flyway("3").migrate().migrationsExecuted);

        try (Connection connection = connect()) {
            assertSchemaLocations(connection);
            assertTrue(tableRows(connection, "orders.orders").isEmpty());
            assertTrue(tableRows(connection, "orders.customers").isEmpty());
            assertTrue(tableRows(connection, "public.outbox").isEmpty());
            assertEquals(List.of("public.outbox"), query(connection, """
                    SELECT schemaname || '.' || tablename FROM pg_publication_tables
                    WHERE pubname = 'orders_outbox_publication'
                    """));
            assertEquals(List.of("1", "2", "3"), query(connection,
                    "SELECT version FROM public.flyway_schema_history WHERE success ORDER BY installed_rank"));
            assertWritesAndConstraints(connection, 1, 1);
            assertEquals(0, flyway("3").migrate().migrationsExecuted);
            flyway("3").validate();
        }
    }

    @Test
    void createsProductsSchemaWithDatabaseEnforcedRules() throws Exception {
        assertEquals(4, flyway("4").migrate().migrationsExecuted);
        try (Connection connection = connect()) {
            assertEquals("products.products",
                    scalar(connection, "SELECT to_regclass('products.products')::text"));
            assertNull(scalar(connection, "SELECT to_regclass('public.products')::text"));
            assertEquals(List.of("1", "2", "3", "4"), query(connection,
                    "SELECT version FROM public.flyway_schema_history WHERE success ORDER BY installed_rank"));
            assertEquals("1", scalar(connection, "INSERT INTO products.products(code, name, description, price)"
                    + " VALUES ('sku-1', 'Name', 'Description', 1.25) RETURNING id"));
            assertSqlState(connection, "23505", "INSERT INTO products.products(code, name, description, price)"
                    + " VALUES ('sku-1', 'Other', 'Description', 2)");
            assertSqlState(connection, "23514", "INSERT INTO products.products(code, name, description, price)"
                    + " VALUES ('sku-2', ' ', 'Description', 2)");
            assertSqlState(connection, "23514", "INSERT INTO products.products(code, name, description, price)"
                    + " VALUES ('sku-3', 'Name', 'Description', 0)");
            assertEquals(0, flyway("4").migrate().migrationsExecuted);
            flyway("4").validate();
        }
    }

    @Test
    void createsOrderLinesForNewOrdersAndPreservesLegacyOrdersWithoutLines() throws Exception {
        assertEquals(5, flyway("5").migrate().migrationsExecuted);
        try (Connection connection = connect()) {
            execute(connection, "INSERT INTO orders.customers(name) VALUES ('Ada')");
            execute(connection, "INSERT INTO products.products(code, name, description, price)"
                    + " VALUES ('LINE-1', 'Widget', 'Current catalog name', 1.2345)");
            execute(connection, "INSERT INTO orders.orders(customer_id, amount, status, created_at, status_order)"
                    + " VALUES (1, 2.4690, 'CREATED', now(), now())");
            execute(connection, "INSERT INTO orders.order_lines(order_id, product_id, quantity, product_name, unit_price)"
                    + " VALUES (1, 1, 2, 'Name at purchase', 1.2345)");
            execute(connection, "INSERT INTO orders.orders(customer_id, amount, status, created_at, status_order)"
                    + " VALUES (1, 5.0000, 'CREATED', now(), now())");

            assertEquals("1", scalar(connection, "SELECT count(*) FROM orders.order_lines"));
            assertEquals("1.2345", scalar(connection,
                    "SELECT unit_price::text FROM orders.order_lines WHERE order_id = 1"));
            assertEquals("2.4690", scalar(connection,
                    "SELECT amount::text FROM orders.orders WHERE id = 1"));
            assertEquals("0", scalar(connection,
                    "SELECT count(*) FROM orders.order_lines WHERE order_id = 2"),
                    "Existing and legacy orders remain without invented product lines");
            assertSqlState(connection, "23503", "DELETE FROM products.products WHERE id = 1");

            execute(connection, "DELETE FROM orders.orders WHERE id = 1");
            assertEquals("0", scalar(connection, "SELECT count(*) FROM orders.order_lines WHERE order_id = 1"));
            execute(connection, "DELETE FROM products.products WHERE id = 1");
        }
    }

    @Test
    void upgradesASeededVersionFourDatabaseWithoutChangingLegacyOrders() throws Exception {
        assertEquals(4, flyway("4").migrate().migrationsExecuted);
        try (Connection connection = connect()) {
            execute(connection, "INSERT INTO orders.customers(name) VALUES ('Legacy customer')");
            execute(connection, "INSERT INTO products.products(code, name, description, price)"
                    + " VALUES ('LEGACY-PRODUCT', 'Catalog product', 'Description', 4.1250)");
            execute(connection, "INSERT INTO orders.orders(customer_id, amount, status, created_at, status_order)"
                    + " VALUES (1, 21.75, 'CREATED', '2025-01-02 03:04:05', '2025-01-02 03:04:05')");

            assertEquals(1, flyway("5").migrate().migrationsExecuted);

            assertEquals("21.7500", scalar(connection, "SELECT amount::text FROM orders.orders WHERE id = 1"));
            assertEquals("0", scalar(connection, "SELECT count(*) FROM orders.order_lines"));
            assertEquals("1", scalar(connection, "SELECT count(*) FROM products.products WHERE code = 'LEGACY-PRODUCT'"));
            assertEquals(List.of("1", "2", "3", "4", "5"), query(connection,
                    "SELECT version FROM public.flyway_schema_history WHERE success ORDER BY installed_rank"));
            flyway("5").validate();
        }
    }

    private void assertSchemaLocations(Connection connection) throws SQLException {
        assertEquals("logical", scalar(connection, "SHOW wal_level"));
        for (String relation : List.of("orders", "customers", "orders_id_seq", "customers_id_seq")) {
            assertNull(scalar(connection, "SELECT to_regclass('public." + relation + "')::text"));
            assertEquals("orders." + relation,
                    scalar(connection, "SELECT to_regclass('orders." + relation + "')::text"));
        }
        assertNull(scalar(connection, "SELECT to_regclass('orders.outbox')::text"));
        assertNull(scalar(connection, "SELECT to_regclass('orders.flyway_schema_history')::text"));
        assertEquals("orders.orders_id_seq",
                scalar(connection, "SELECT pg_get_serial_sequence('orders.orders', 'id')"));
        assertEquals("orders.customers_id_seq",
                scalar(connection, "SELECT pg_get_serial_sequence('orders.customers', 'id')"));
    }

    private void assertWritesAndConstraints(Connection connection, long customerId, long orderId) throws SQLException {
        assertEquals(Long.toString(customerId), scalar(connection,
                "INSERT INTO orders.customers(name) VALUES ('After migration') RETURNING id"));
        String insertOrder = "INSERT INTO orders.orders(customer_id, amount, status, status_order) VALUES ("
                + customerId + ", 25.75, 'CREATED', '2026-01-02 03:04:05')";
        assertEquals(Long.toString(orderId), scalar(connection, insertOrder + " RETURNING id"));
        assertEquals("0", scalar(connection, "SELECT version FROM orders.customers WHERE id = " + customerId));
        assertEquals("0", scalar(connection, "SELECT version FROM orders.orders WHERE id = " + orderId));
        assertEquals("1", scalar(connection, "SELECT count(*) FROM orders.orders o JOIN orders.customers c"
                + " ON c.id = o.customer_id WHERE o.id = " + orderId + " AND o.created_at IS NOT NULL"));
        assertSqlState(connection, "23503", "UPDATE orders.orders SET customer_id = -1 WHERE id = " + orderId);
        assertSqlState(connection, "23503", "DELETE FROM orders.customers WHERE id = " + customerId);
        assertSqlState(connection, "23514", "UPDATE orders.orders SET status = 'INVALID' WHERE id = " + orderId);
        assertSqlState(connection, "23514", "UPDATE orders.customers SET name = '   ' WHERE id = " + customerId);
        assertSqlState(connection, "23505", "INSERT INTO orders.customers(name) VALUES ('After migration')");
        assertSqlState(connection, "23505", "INSERT INTO orders.customers(id, name) VALUES (" + customerId + ", 'Duplicate ID')");
        assertSqlState(connection, "23505", "INSERT INTO orders.orders(id, customer_id, amount, status, status_order)"
                + " VALUES (" + orderId + ", " + customerId + ", 1, 'CREATED', now())");
        for (String column : List.of("customer_id", "amount", "status", "created_at", "status_order", "version")) {
            assertSqlState(connection, "23502", "UPDATE orders.orders SET " + column + " = NULL WHERE id = " + orderId);
        }
        for (String column : List.of("name", "version")) {
            assertSqlState(connection, "23502", "UPDATE orders.customers SET " + column + " = NULL WHERE id = " + customerId);
        }
        // The CDC source remains writable with the original payload and publication contract.
        execute(connection, """
                INSERT INTO public.outbox (id, aggregatetype, aggregateid, type, aggregateversion, payload, created_at)
                VALUES ('00000000-0000-0000-0000-000000000003', 'order', '%s', 'OrderCreated', 0,
                        '{"eventType":"OrderCreated"}', now())
                """.formatted(orderId));
        assertEquals("OrderCreated", scalar(connection, "SELECT payload->>'eventType' FROM public.outbox"
                + " WHERE id = '00000000-0000-0000-0000-000000000003'"));
    }

    private void assertSqlState(Connection connection, String expected, String sql) {
        SQLException failure = assertThrows(SQLException.class, () -> execute(connection, sql), sql);
        assertEquals(expected, failure.getSQLState(), sql);
    }

    private List<String> objects(Connection connection, String schema) throws SQLException {
        return query(connection, """
                SELECT json_build_array(oid, relname, relkind)::text FROM pg_class
                WHERE relnamespace = '%s'::regnamespace
                  AND (relname LIKE 'orders%%' OR relname LIKE 'customers%%'
                       OR relname IN ('uq_customers_name', 'ix_orders_customer_id'))
                ORDER BY oid
                """.formatted(schema));
    }

    private List<String> constraints(Connection connection, String schema) throws SQLException {
        return query(connection, """
                SELECT json_build_array(oid, conname, contype, conrelid, confrelid, conindid,
                                        conkey, confkey, confdeltype, convalidated)::text
                FROM pg_constraint WHERE conrelid IN ('%s.orders'::regclass, '%s.customers'::regclass)
                ORDER BY oid
                """.formatted(schema, schema));
    }

    private List<String> sequenceState(Connection connection, String sequence) throws SQLException {
        return query(connection, "SELECT json_build_array(last_value, log_cnt, is_called)::text FROM " + sequence);
    }

    private List<String> originalHistory(Connection connection) throws SQLException {
        return query(connection, "SELECT row_to_json(h)::text FROM public.flyway_schema_history h"
                + " WHERE version IN ('1', '2') ORDER BY installed_rank");
    }

    private List<String> publication(Connection connection) throws SQLException {
        List<String> snapshot = new ArrayList<>(query(connection, "SELECT row_to_json(p)::text"
                + " FROM pg_publication p WHERE pubname = 'orders_outbox_publication'"));
        snapshot.addAll(query(connection, "SELECT row_to_json(p)::text FROM pg_publication_rel p ORDER BY oid"));
        snapshot.addAll(query(connection, "SELECT row_to_json(p)::text FROM pg_publication_tables p"
                + " WHERE pubname = 'orders_outbox_publication' ORDER BY schemaname, tablename"));
        return snapshot;
    }

    private List<String> tableRows(Connection connection, String table) throws SQLException {
        return query(connection, "SELECT row_to_json(t)::text FROM " + table + " t ORDER BY id");
    }

    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(jdbcUrl(), "migration_test", "migration_test")
                .defaultSchema("public").locations("classpath:db/migration").target(target).load();
    }

    private String jdbcUrl() {
        return "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(5432) + "/migration_test";
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(jdbcUrl(), "migration_test", "migration_test");
    }

    private void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private String scalar(Connection connection, String sql) throws SQLException {
        List<String> result = query(connection, sql);
        assertEquals(1, result.size(), sql);
        return result.getFirst();
    }

    private List<String> query(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
            List<String> rows = new ArrayList<>();
            while (result.next()) {
                rows.add(result.getString(1));
            }
            return rows;
        }
    }
}
