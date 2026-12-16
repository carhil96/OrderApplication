package com.example.app.orders.application.port.out;
import com.example.app.orders.domain.Order;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public interface OrderStore {
  Order save(Order order);
  Optional<Order> findById(Integer id);
  List<Order> findAll();
  List<Order> findByCustomerIds(Set<Long> customerIds);
  boolean existsByCustomerId(Long customerId);
  void delete(Integer id);
  BigDecimal averageAmountCreatedBetween(Instant from, Instant to);
}
