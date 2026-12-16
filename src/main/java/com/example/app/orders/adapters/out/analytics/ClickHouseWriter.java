package com.example.app.orders.adapters.out.analytics;

import com.example.app.orders.adapters.out.events.OrderEvent;
import com.example.app.orders.adapters.out.events.CustomerSnapshot;
import com.example.app.orders.adapters.out.events.OrderSnapshot;
import com.example.app.orders.adapters.out.events.OrderDeletedSnapshot;
import com.example.app.orders.adapters.out.analytics.ClickHousePersistenceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;

/** Persiste en ClickHouse una copia de cada pedido procesado desde Kafka. */
@Component
public class ClickHouseWriter {

    private static final Logger log = LoggerFactory.getLogger(ClickHouseWriter.class);
    private static final String INSERT_SQL = "INSERT INTO %s "
            + "(id, customer, amount, status, created_at) "
            + "SETTINGS insert_deduplicate = 1, insert_deduplication_token = '%s' "
            + "VALUES (?, ?, ?, ?, ?)";
    private static final String ENABLE_DEDUPLICATION_SQL = "ALTER TABLE %s "
            + "MODIFY SETTING non_replicated_deduplication_window = 10000";
    private static final String INSERT_ORDER_VERSION_SQL = "INSERT INTO default.order_versions "
            + "(id, customer_id, amount, status, created_at, status_order, version, is_deleted) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, 0)";
    private static final String INSERT_ORDER_TOMBSTONE_SQL = "INSERT INTO default.order_versions "
            + "(id, version, is_deleted) VALUES (?, ?, 1)";
    private static final String INSERT_CUSTOMER_VERSION_SQL = "INSERT INTO default.customer_versions "
            + "(id, name, version, is_deleted) VALUES (?, ?, ?, ?)";
    private final String jdbcUrl;
    private final String tableName;
    private volatile boolean deduplicationEnabled;

    @Autowired
    public ClickHouseWriter(@Value("${clickhouse.jdbc-url}") String jdbcUrl) {
        this(jdbcUrl, "default.orders_legacy");
    }

    /** Crea el adaptador con el endpoint local predeterminado para pruebas directas. */
    public ClickHouseWriter() {
        this("jdbc:clickhouse://localhost:8123/default", "default.orders_legacy");
    }

    ClickHouseWriter(String jdbcUrl, String tableName) {
        if (!tableName.matches("[A-Za-z0-9_]+\\.[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid ClickHouse table name: " + tableName);
        }
        this.jdbcUrl = jdbcUrl;
        this.tableName = tableName;
    }

    /** Inserta un evento con un token estable para reconocer sus reintentos. */
    public void persist(OrderEvent event) {
        String token = "order-" + event.getId();
        String sql = INSERT_SQL.formatted(tableName, token);

        try (Connection connection = DriverManager.getConnection(jdbcUrl)) {
            enableDeduplicationIfNeeded(connection);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, event.getId());
                statement.setString(2, event.getCustomer());
                statement.setBigDecimal(3, event.getAmount());
                statement.setString(4, event.getStatus());
                statement.setTimestamp(5, Timestamp.from(
                        event.getCreatedAt() != null ? event.getCreatedAt() : Instant.now()));
                statement.executeUpdate();
                log.info("Persisted order {} to ClickHouse", event.getId());
            }
        } catch (SQLException e) {
            throw new ClickHousePersistenceException(
                    "Could not persist order " + event.getId() + " to ClickHouse", e);
        }
    }

    /** Inserta un snapshot versionado; las lecturas actuales escogen la versión máxima por ID. */
    public void persist(OrderSnapshot event) {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement statement = connection.prepareStatement(INSERT_ORDER_VERSION_SQL)) {
            statement.setInt(1, event.id());
            statement.setLong(2, event.customerId());
            statement.setBigDecimal(3, event.amount());
            statement.setString(4, event.status());
            statement.setTimestamp(5, Timestamp.from(event.createdAt()));
            statement.setTimestamp(6, Timestamp.from(event.statusOrder()));
            statement.setLong(7, event.version());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new ClickHousePersistenceException("Could not persist order snapshot " + event.id(), e);
        }
    }

    /** Inserta la marca de borrado con su versión para ocultar cualquier snapshot anterior. */
    public void persist(OrderDeletedSnapshot event) {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement statement = connection.prepareStatement(INSERT_ORDER_TOMBSTONE_SQL)) {
            statement.setInt(1, event.id());
            statement.setLong(2, event.version());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new ClickHousePersistenceException("Could not persist order deletion " + event.id(), e);
        }
    }

    /** Inserta una versión del cliente, incluyendo tombstones de eliminación. */
    public void persist(CustomerSnapshot event) {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             PreparedStatement statement = connection.prepareStatement(INSERT_CUSTOMER_VERSION_SQL)) {
            statement.setLong(1, event.id());
            statement.setString(2, event.name() == null ? "" : event.name());
            statement.setLong(3, event.version());
            statement.setByte(4, (byte) (event.deleted() ? 1 : 0));
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new ClickHousePersistenceException("Could not persist customer snapshot " + event.id(), e);
        }
    }

    private void enableDeduplicationIfNeeded(Connection connection) throws SQLException {
        if (deduplicationEnabled) {
            return;
        }
        synchronized (this) {
            if (deduplicationEnabled) {
                return;
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute(ENABLE_DEDUPLICATION_SQL.formatted(tableName));
            }
            deduplicationEnabled = true;
        }
    }
}
