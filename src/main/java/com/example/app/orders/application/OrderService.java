package com.example.app.orders.application;

import com.example.app.orders.application.port.in.*;
import com.example.app.orders.application.port.out.*;
import com.example.app.products.application.port.in.ProductCatalog;
import com.example.app.products.application.port.in.ProductSnapshot;
import com.example.app.orders.domain.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static com.example.app.orders.domain.BusinessRuleException.Code.*;

public final class OrderService implements OrderUseCases {
  private final OrderStore orders;
  private final CustomerStore customers;
  private final OrderEvents events;
  private final Transactions transactions;
  private final Clock clock;
  private final ProductCatalog products;

  public OrderService(OrderStore orders, CustomerStore customers, OrderEvents events,
      Transactions transactions, Clock clock, ProductCatalog products) {
    this.orders = orders;
    this.customers = customers;
    this.events = events;
    this.transactions = transactions;
    this.clock = clock;
    this.products = products;
  }

  @Override
  public Order createOrder(CreateOrderCommand command) {
    return transactions.write(() -> {
      if (command == null || command.lines() == null || command.lines().isEmpty()) {
        throw new BusinessRuleException(INVALID_INPUT, "an order must contain at least one product line");
      }
      if (command.customer() == null) {
        throw new BusinessRuleException(INVALID_INPUT, "customer is required");
      }
      for (OrderLineCommand line : command.lines()) {
        if (line == null || line.productId() == null || line.productId() <= 0) {
          throw new BusinessRuleException(INVALID_INPUT, "each order line must include a positive product id");
        }
        if (line.quantity() <= 0) {
          throw new BusinessRuleException(INVALID_INPUT, "quantity must be greater than zero");
        }
      }
      Customer customer = customers.findByName(command.customer()).orElseThrow(
          () -> new BusinessRuleException(INVALID_INPUT, "customer does not exist"));
      Set<Long> productIds = command.lines().stream().map(OrderLineCommand::productId)
          .collect(java.util.stream.Collectors.toSet());
      Map<Long, ProductSnapshot> productSnapshots = products.findByIds(productIds).stream()
          .collect(java.util.stream.Collectors.toMap(ProductSnapshot::getId, snapshot -> snapshot));
      Set<Long> missing = new TreeSet<>(productIds);
      missing.removeAll(productSnapshots.keySet());
      if (!missing.isEmpty()) {
        throw new BusinessRuleException(NOT_FOUND, "products do not exist: " + missing);
      }
      List<OrderLine> lines = command.lines().stream().map(line -> {
        ProductSnapshot snapshot = productSnapshots.get(line.productId());
        return new OrderLine(snapshot.getId(), line.quantity(), snapshot.getName(), snapshot.getPrice());
      }).toList();
      Order saved = orders.save(Order.create(customer, lines, clock.instant()));
      events.orderChanged(saved, "OrderCreated");
      return saved;
    });
  }

  @Override
  public List<Order> findAll() { return transactions.read(orders::findAll); }

  @Override
  public Order findById(Integer id) {
    return transactions.read(() -> orders.findById(id).orElse(null));
  }

  @Override
  public Map<Long, List<Order>> findOrdersByCustomerIds(Set<Long> customerIds) {
    return transactions.read(() -> {
      Map<Long, List<Order>> grouped = new LinkedHashMap<>();
      customerIds.forEach(id -> grouped.put(id, new ArrayList<>()));
      if (!customerIds.isEmpty()) {
        orders.findByCustomerIds(customerIds).forEach(
            order -> grouped.get(order.customer().id()).add(order));
      }
      return grouped;
    });
  }

  @Override
  public Order updateStatus(Integer id, String requestedStatus) {
    return transactions.write(() -> {
      if (!"DELIVERED".equals(requestedStatus)) {
        throw new BusinessRuleException(INVALID_INPUT, "only CREATED to DELIVERED is supported");
      }
      Order order = orders.findById(id).orElseThrow(
          () -> new BusinessRuleException(NOT_FOUND, "order not found"));
      Order saved = orders.save(order.deliver(clock.instant()));
      events.orderChanged(saved, "OrderStatusChanged");
      return saved;
    });
  }

  @Override
  public void delete(Integer id) {
    transactions.write(() -> {
      Order order = orders.findById(id).orElseThrow(
          () -> new BusinessRuleException(NOT_FOUND, "order not found"));
      events.orderDeleted(order, order.version() + 1);
      orders.delete(id);
      return null;
    });
  }

  @Override
  public BigDecimal averageAmountCreatedBetween(Instant from, Instant to) {
    return transactions.read(() -> orders.averageAmountCreatedBetween(from, to));
  }
}
