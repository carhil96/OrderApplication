package com.example.app.orders.adapters.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface JpaOrderRepository extends JpaRepository<OrderEntity, Integer> {
  @Override @EntityGraph(attributePaths = {"customerRecord", "lines"})
  List<OrderEntity> findAll();
  @Override @EntityGraph(attributePaths = {"customerRecord", "lines"})
  Optional<OrderEntity> findById(Integer id);
  @EntityGraph(attributePaths = {"customerRecord", "lines"})
  List<OrderEntity> findAllByCustomerRecordIdIn(Set<Long> customerIds);
  boolean existsByCustomerRecordId(Long customerId);
  @Query(value = "SELECT AVG(amount) FROM orders.orders WHERE created_at >= :from AND created_at < :to", nativeQuery = true)
  BigDecimal averageAmountCreatedBetween(Instant from, Instant to);
}
