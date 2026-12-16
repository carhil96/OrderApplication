package com.example.app.orders.adapters.out.persistence;

import com.example.app.orders.application.port.out.OrderEvents;
import com.example.app.orders.domain.Customer;
import com.example.app.orders.domain.Order;
import com.example.app.orders.adapters.out.events.*;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
@Transactional(propagation = Propagation.MANDATORY)
public class JpaOutboxEvents implements OrderEvents {
  private final JpaOutboxRepository outbox;
  private final JsonMapper mapper;
  private final Clock clock;
  public JpaOutboxEvents(JpaOutboxRepository outbox, JsonMapper mapper, Clock clock) {
    this.outbox = outbox;
    this.mapper = mapper;
    this.clock = clock;
  }
  public void orderChanged(Order order, String type) {
    OrderSnapshot snapshot = new OrderSnapshot(order.id(), order.customer().id(), order.customer().name(),
        order.amount(), order.status(), order.createdAt(), order.statusOrder(), order.version(),
        order.lines().stream().map(line -> new OrderLineSnapshot(line.productId(), line.quantity(),
            line.productName(), line.unitPrice())).toList());
    append("order", order.id().toString(), type, order.version(), order.statusOrder(), snapshot);
  }
  public void orderDeleted(Order order, long deletionVersion) {
    OrderDeletedSnapshot snapshot = new OrderDeletedSnapshot(order.id(), deletionVersion, true);
    append("order", order.id().toString(), "OrderDeleted", deletionVersion, clock.instant(), snapshot);
  }
  public void customerChanged(Customer customer, String type, long version, boolean deleted) {
    CustomerSnapshot snapshot = new CustomerSnapshot(customer.id(), deleted ? null : customer.name(), version, deleted);
    append("customer", customer.id().toString(), type, version, clock.instant(), snapshot);
  }
  private void append(String aggregateType, String id, String type, long version, Instant occurredAt, Object snapshot) {
    OutboxPayload payload = new OutboxPayload(type, id, version, occurredAt,
        mapper.readTree(mapper.writeValueAsString(snapshot)));
    outbox.save(new OutboxEventEntity(aggregateType, id, type, version,
        mapper.readTree(mapper.writeValueAsString(payload)), clock.instant()));
  }
}
