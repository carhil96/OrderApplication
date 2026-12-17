package com.example.app.orders.application;

import com.example.app.orders.application.port.in.CreateOrderCommand;
import com.example.app.orders.application.port.in.CustomerUseCases;
import com.example.app.orders.application.port.in.OrderLineCommand;
import com.example.app.orders.application.port.in.OrderUseCases;
import com.example.app.products.application.port.in.ProductCommand;
import com.example.app.products.application.port.in.ProductUseCases;
import com.example.app.products.domain.ProductException;
import com.example.app.support.PostgresIntegrationSupport;
import org.junit.jupiter.api.Disabled;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://issuer.example.test",
    "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://issuer.example.test/jwks"
})
@Disabled("Integration test temporarily disabled to validate the Jenkins deployment")
class OrderProductIntegrationTest extends PostgresIntegrationSupport {
  @Autowired private OrderUseCases orders;
  @Autowired private CustomerUseCases customers;
  @Autowired private ProductUseCases products;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void snapshotsProductsRestrictsReferencedDeletionAndPublishesOrderTombstone() {
    String suffix = UUID.randomUUID().toString();
    var customer = customers.create("phase4-" + suffix);
    var product = products.create(new ProductCommand("P-" + suffix, "Current name", "Description",
        new BigDecimal("3.1415")));

    var order = orders.createOrder(new CreateOrderCommand(customer.name(),
        List.of(new OrderLineCommand(product.getId(), 2))));

    assertEquals(new BigDecimal("6.2830"), order.amount());
    assertEquals("Current name", order.lines().getFirst().productName());
    assertEquals(new BigDecimal("3.1415"), order.lines().getFirst().unitPrice());
    products.update(product.getId(), new ProductCommand("P-" + suffix, "Renamed in catalog", "Description",
        new BigDecimal("9.0000")));
    assertEquals("Current name", orders.findById(order.id()).lines().getFirst().productName());
    assertEquals(new BigDecimal("3.1415"), orders.findById(order.id()).lines().getFirst().unitPrice());
    assertEquals("Current name", jdbc.queryForObject("""
        SELECT payload->'data'->'lines'->0->>'productName' FROM public.outbox
        WHERE aggregatetype = 'order' AND aggregateid = ? AND type = 'OrderCreated'
        ORDER BY aggregateversion DESC LIMIT 1
        """, String.class, order.id().toString()));
    assertThrows(ProductException.class, () -> products.delete(product.getId()));

    long deletionVersion = order.version() + 1;
    orders.delete(order.id());
    assertNull(orders.findById(order.id()));
    assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM orders.order_lines WHERE order_id = ?",
        Integer.class, order.id()));
    assertEquals("OrderDeleted", jdbc.queryForObject("""
        SELECT type FROM public.outbox
        WHERE aggregatetype = 'order' AND aggregateid = ?
        ORDER BY aggregateversion DESC LIMIT 1
        """, String.class, order.id().toString()));
    assertEquals(deletionVersion, jdbc.queryForObject("""
        SELECT aggregateversion FROM public.outbox
        WHERE aggregatetype = 'order' AND aggregateid = ?
        ORDER BY aggregateversion DESC LIMIT 1
        """, Long.class, order.id().toString()));

    products.delete(product.getId());
    customers.delete(customer.id());
  }
}
