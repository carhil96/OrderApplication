package com.example.app.orders.domain;

import java.math.BigDecimal;

/** Línea de pedido con la referencia y los datos de producto vigentes al comprar. */
public record OrderLine(Long productId, int quantity, String productName, BigDecimal unitPrice) {
  public OrderLine {
    if (productId == null || productId <= 0) {
      throw new BusinessRuleException(BusinessRuleException.Code.INVALID_INPUT, "product id must be positive");
    }
    if (quantity <= 0) {
      throw new BusinessRuleException(BusinessRuleException.Code.INVALID_INPUT, "quantity must be greater than zero");
    }
    if (productName == null || productName.isBlank()) {
      throw new BusinessRuleException(BusinessRuleException.Code.INVALID_INPUT, "product name must not be blank");
    }
    if (unitPrice == null || unitPrice.signum() <= 0) {
      throw new BusinessRuleException(BusinessRuleException.Code.INVALID_INPUT, "product price must be greater than zero");
    }
  }

  /** Calcula el subtotal histórico de la línea usando el precio guardado al crearla. */
  public BigDecimal subtotal() {
    return unitPrice.multiply(BigDecimal.valueOf(quantity));
  }
}
