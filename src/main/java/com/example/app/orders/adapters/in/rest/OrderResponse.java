package com.example.app.orders.adapters.in.rest;

import com.example.app.orders.domain.Order;
import com.example.app.orders.domain.OrderLine;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Contrato REST público, independiente de los detalles internos del dominio. */
public record OrderResponse(Integer id, String customer, BigDecimal amount, String status,
                            Instant createdAt, Instant statusOrder, List<OrderLineResponse> lines) {
  public static OrderResponse from(Order order) {
    return new OrderResponse(order.id(), order.customer() == null ? null : order.customer().name(),
        order.amount(), order.status(), order.createdAt(), order.statusOrder(),
        order.lines().stream().map(OrderLineResponse::from).toList());
  }
}
