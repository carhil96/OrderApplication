package com.example.app.orders.adapters.out.persistence;

import com.example.app.orders.domain.Customer;
import jakarta.persistence.*;

@Entity
@Table(name = "customers", schema = "orders")
public class CustomerEntity {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @Column(nullable = false, length = 200, unique = true)
  private String name;
  @Version @Column(nullable = false)
  private Long version;
  protected CustomerEntity() {}
  CustomerEntity(String name) { this.name = name; }
  void rename(String name) { this.name = name; }
  Customer toDomain() { return new Customer(id, name, version); }
}
