package com.example.app.orders.adapters.in.rest;

import com.example.app.orders.domain.OrderLine;
import java.math.BigDecimal;

/** Snapshot de producto y cantidad devuelto junto al pedido REST. */
public record OrderLineResponse(Long productId, int quantity, String productName, BigDecimal unitPrice) {
  /** Adapta una línea del dominio al formato de salida REST. */
  public static OrderLineResponse from(OrderLine line) {
    return new OrderLineResponse(line.productId(), line.quantity(), line.productName(), line.unitPrice());
  }
}
