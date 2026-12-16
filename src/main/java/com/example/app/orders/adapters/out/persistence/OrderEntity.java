package com.example.app.orders.adapters.out.persistence;

import com.example.app.orders.domain.Order;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders", schema = "orders")
public class OrderEntity {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "customer_id", nullable = false, foreignKey = @ForeignKey(name = "fk_orders_customer"))
  private CustomerEntity customerRecord;
  @Column(nullable = false, precision = 19, scale = 4)
  private BigDecimal amount;
  private String status;
  private Instant createdAt;
  private Instant statusOrder;
  @Version @Column(nullable = false)
  private Long version;
  @OneToMany(mappedBy = "orderRecord", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<OrderLineEntity> lines = new ArrayList<>();
  protected OrderEntity() {}
  void copyFrom(Order order, CustomerEntity customer) {
    this.customerRecord = customer;
    this.amount = order.amount();
    this.status = order.status();
    this.createdAt = order.createdAt();
    this.statusOrder = order.statusOrder();
    if (id == null) {
      order.lines().stream().map(line -> OrderLineEntity.from(line, this)).forEach(lines::add);
    }
  }
  Order toDomain() {
    return new Order(id, customerRecord.toDomain(), amount, status, createdAt, statusOrder, version,
        lines.stream().map(OrderLineEntity::toDomain).toList());
  }
}
