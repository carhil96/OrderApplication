package com.example.app.orders.adapters.out.persistence;

import com.example.app.orders.domain.OrderLine;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Entidad JPA de una línea, con snapshot separado de la entidad Product. */
@Entity
@Table(name = "order_lines", schema = "orders")
public class OrderLineEntity {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "order_id", nullable = false,
      foreignKey = @ForeignKey(name = "fk_order_lines_order"))
  private OrderEntity orderRecord;
  @Column(name = "product_id", nullable = false)
  private Long productId;
  @Column(nullable = false)
  private Integer quantity;
  @Column(name = "product_name", nullable = false, length = 200)
  private String productName;
  @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
  private BigDecimal unitPrice;

  protected OrderLineEntity() {}

  private OrderLineEntity(OrderLine line, OrderEntity orderRecord) {
    this.orderRecord = orderRecord;
    this.productId = line.productId();
    this.quantity = line.quantity();
    this.productName = line.productName();
    this.unitPrice = line.unitPrice();
  }

  /** Construye la fila persistente y la vincula al pedido que la contiene. */
  static OrderLineEntity from(OrderLine line, OrderEntity orderRecord) {
    return new OrderLineEntity(line, orderRecord);
  }

  /** Convierte la fila a un snapshot de dominio independiente de JPA. */
  OrderLine toDomain() {
    return new OrderLine(productId, quantity, productName, unitPrice);
  }
}
