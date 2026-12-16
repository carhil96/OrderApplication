package com.example.app.orders.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import static com.example.app.orders.domain.BusinessRuleException.Code.CONFLICT;

public record Order(Integer id, Customer customer, BigDecimal amount, String status,
                    Instant createdAt, Instant statusOrder, long version, List<OrderLine> lines) {
  public Order {
    lines = lines == null ? List.of() : List.copyOf(lines);
  }

  /** Conserva compatibilidad interna con pedidos históricos que todavía no tienen líneas. */
  public Order(Integer id, Customer customer, BigDecimal amount, String status,
      Instant createdAt, Instant statusOrder, long version) {
    this(id, customer, amount, status, createdAt, statusOrder, version, List.of());
  }

  /** Crea un pedido nuevo, exige al menos una línea y calcula su total a partir de snapshots. */
  public static Order create(Customer customer, List<OrderLine> lines, Instant now) {
    if (lines == null || lines.isEmpty()) {
      throw new BusinessRuleException(BusinessRuleException.Code.INVALID_INPUT,
          "an order must contain at least one product line");
    }
    List<OrderLine> immutableLines = List.copyOf(lines);
    BigDecimal amount = immutableLines.stream().map(OrderLine::subtotal)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new Order(null, customer, amount, "CREATED", now, now, 0, immutableLines);
  }
  public Order deliver(Instant now) {
    if ("DELIVERED".equals(status)) {
      throw new BusinessRuleException(CONFLICT, "order is already DELIVERED");
    }
    if (!"CREATED".equals(status)) {
      throw new BusinessRuleException(CONFLICT, "invalid order status transition");
    }
    return new Order(id, customer, amount, "DELIVERED", createdAt, now, version, lines);
  }
}
