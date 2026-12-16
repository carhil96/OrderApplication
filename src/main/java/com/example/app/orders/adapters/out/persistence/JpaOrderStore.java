package com.example.app.orders.adapters.out.persistence;

import com.example.app.orders.application.port.out.OrderStore;
import com.example.app.orders.domain.Order;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import static com.example.app.orders.domain.BusinessRuleException.Code.NOT_FOUND;
import com.example.app.orders.domain.BusinessRuleException;

@Repository
public class JpaOrderStore implements OrderStore {
  private final JpaOrderRepository orders;
  private final JpaCustomerRepository customers;
  public JpaOrderStore(JpaOrderRepository orders, JpaCustomerRepository customers) {
    this.orders = orders;
    this.customers = customers;
  }
  public Order save(Order order) {
    OrderEntity entity = order.id() == null ? new OrderEntity() : orders.findById(order.id()).orElseThrow();
    entity.copyFrom(order, customers.getReferenceById(order.customer().id()));
    try {
      return orders.saveAndFlush(entity).toDomain();
    } catch (DataIntegrityViolationException exception) {
      for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
        if (cause instanceof ConstraintViolationException violation
            && "fk_order_lines_product".equals(violation.getConstraintName())) {
          throw new BusinessRuleException(NOT_FOUND, "a product was removed while the order was being created");
        }
      }
      throw exception;
    }
  }
  public Optional<Order> findById(Integer id) { return orders.findById(id).map(OrderEntity::toDomain); }
  public List<Order> findAll() { return orders.findAll().stream().map(OrderEntity::toDomain).toList(); }
  public List<Order> findByCustomerIds(Set<Long> ids) {
    return orders.findAllByCustomerRecordIdIn(ids).stream().map(OrderEntity::toDomain).toList();
  }
  public boolean existsByCustomerId(Long id) { return orders.existsByCustomerRecordId(id); }
  public void delete(Integer id) { orders.deleteById(id); orders.flush(); }
  public BigDecimal averageAmountCreatedBetween(Instant from, Instant to) {
    return orders.averageAmountCreatedBetween(from, to);
  }
}
