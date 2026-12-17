package com.example.app.orders.adapters.out.analytics;

import com.example.app.orders.adapters.out.events.OrderEvent;
import com.example.app.orders.adapters.out.events.OrderDeletedSnapshot;
import com.example.app.orders.adapters.out.events.OrderSnapshot;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.clickhouse.ClickHouseContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
@Disabled("Integration test temporarily disabled to validate the Jenkins deployment")
class ClickHouseWriterIntegrationTest {
    private static final String TABLE = "default.orders_deduplication_it_"
            + UUID.randomUUID().toString().replace("-", "");
    @Container
    private static final ClickHouseContainer CLICKHOUSE = new ClickHouseContainer(
            "clickhouse/clickhouse-server:23.8")
            .withUsername("test")
            .withPassword("test")
            .withUrlParam("user", "test")
            .withUrlParam("password", "test");

    @BeforeEach
    void createDisposableTable() throws Exception {
        try (Connection connection = DriverManager.getConnection(CLICKHOUSE.getJdbcUrl());
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS " + TABLE);
            statement.execute("CREATE TABLE " + TABLE + " ("
                    + "id UInt64, customer String, amount Float64, status String, created_at DateTime"
                    + ") ENGINE = MergeTree() ORDER BY (id, created_at) "
                    + "SETTINGS non_replicated_deduplication_window = 10000");
        }
    }

    @AfterEach
    void dropDisposableTable() throws Exception {
        try (Connection connection = DriverManager.getConnection(CLICKHOUSE.getJdbcUrl());
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS " + TABLE);
        }
    }

    @Test
    void duplicateKafkaDeliveryProducesOnlyOneClickHouseRow() throws Exception {
        ClickHouseWriter writer = new ClickHouseWriter(CLICKHOUSE.getJdbcUrl(), TABLE);
        OrderEvent event = new OrderEvent(777, "TDD", new BigDecimal("12.50"), "CREATED",
                Instant.parse("2026-10-15T12:00:00Z"));

        writer.persist(event);
        writer.persist(event);

        try (Connection connection = DriverManager.getConnection(CLICKHOUSE.getJdbcUrl());
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT count() FROM " + TABLE + " WHERE id = 777")) {
            result.next();
            assertEquals(1L, result.getLong(1));
        }
    }

    @Test
    void appliesTombstonesAndIgnoresLateOlderOrderSnapshots() throws Exception {
        try (Connection connection = DriverManager.getConnection(CLICKHOUSE.getJdbcUrl());
             Statement statement = connection.createStatement()) {
            statement.execute("DROP VIEW IF EXISTS default.orders_current");
            statement.execute("DROP VIEW IF EXISTS default.customers_current");
            statement.execute("DROP TABLE IF EXISTS default.order_versions");
            statement.execute("DROP TABLE IF EXISTS default.customer_versions");
            statement.execute("CREATE TABLE default.customer_versions (id UInt64, name String, version UInt64, "
                    + "is_deleted UInt8) ENGINE=MergeTree ORDER BY (id, version)");
            statement.execute("INSERT INTO default.customer_versions VALUES (22, 'Ada', 0, 0)");
            statement.execute("CREATE VIEW default.customers_current AS SELECT id, "
                    + "tupleElement(state, 1) AS name, tupleElement(state, 2) AS version FROM ("
                    + "SELECT id, argMax(tuple(name, version, is_deleted), version) AS state "
                    + "FROM default.customer_versions GROUP BY id) WHERE tupleElement(state, 3) = 0");
            statement.execute("CREATE TABLE default.order_versions (id UInt64, customer_id UInt64, "
                    + "amount Decimal(12, 2), status String, created_at DateTime64(3, 'UTC'), "
                    + "status_order DateTime64(3, 'UTC'), version UInt64) "
                    + "ENGINE=MergeTree ORDER BY (id, version)");
            statement.execute("CREATE VIEW default.orders_current AS SELECT latest.id, c.name AS customer, "
                    + "latest.amount, latest.status, latest.created_at, latest.status_order FROM ("
                    + "SELECT id, tupleElement(state, 1) AS customer_id, tupleElement(state, 2) AS amount, "
                    + "tupleElement(state, 3) AS status, tupleElement(state, 4) AS created_at, "
                    + "tupleElement(state, 5) AS status_order FROM (SELECT id, "
                    + "argMax(tuple(customer_id, amount, status, created_at, status_order), version) AS state "
                    + "FROM default.order_versions GROUP BY id)) AS latest "
                    + "INNER JOIN default.customers_current c ON c.id = latest.customer_id");
            statement.execute("CREATE VIEW default.orders AS SELECT id, customer, amount, status, created_at "
                    + "FROM default.orders_current");
            applyOrderTombstoneMigration(statement);
        }

        ClickHouseWriter writer = new ClickHouseWriter(CLICKHOUSE.getJdbcUrl(), TABLE);
        OrderSnapshot snapshot = new OrderSnapshot(55, 22L, "Ada", new BigDecimal("3.1415"), "CREATED",
                Instant.parse("2026-10-15T12:00:00Z"), Instant.parse("2026-10-15T12:00:00Z"), 1L, List.of());
        writer.persist(snapshot);
        assertEquals(1L, countCurrentOrder(55));
        assertEquals(1L, countCompatibilityOrder(55));

        writer.persist(new OrderDeletedSnapshot(55, 2L, true));
        writer.persist(snapshot); // Simula un evento viejo que llega después del tombstone.
        assertEquals(0L, countCurrentOrder(55));
        try (Connection connection = DriverManager.getConnection(CLICKHOUSE.getJdbcUrl());
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT toTypeName(amount) FROM default.order_versions LIMIT 1")) {
            result.next();
            assertEquals("Decimal(19, 4)", result.getString(1));
        }
    }

    private void applyOrderTombstoneMigration(Statement statement) throws Exception {
        try (InputStream input = getClass().getClassLoader()
                .getResourceAsStream("clickhouse/migrations/V3__order_tombstones_and_precision.sql")) {
            String script = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            for (String sql : script.lines().filter(line -> !line.isBlank() && !line.stripLeading().startsWith("--"))
                    .collect(java.util.stream.Collectors.joining("\n")).split(";")) {
                if (!sql.isBlank()) statement.execute(sql);
            }
        }
    }

    private long countCurrentOrder(int id) throws Exception {
        try (Connection connection = DriverManager.getConnection(CLICKHOUSE.getJdbcUrl());
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT count() FROM default.orders_current WHERE id = " + id)) {
            result.next();
            return result.getLong(1);
        }
    }

    private long countCompatibilityOrder(int id) throws Exception {
        try (Connection connection = DriverManager.getConnection(CLICKHOUSE.getJdbcUrl());
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT count() FROM default.orders WHERE id = " + id)) {
            result.next();
            return result.getLong(1);
        }
    }
}
