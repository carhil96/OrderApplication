package com.example.app.orders.application.port.in;
import com.example.app.orders.domain.Order;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public interface OrderUseCases {
  Order createOrder(CreateOrderCommand command);
  List<Order> findAll();
  Order findById(Integer id);
  Map<Long, List<Order>> findOrdersByCustomerIds(Set<Long> customerIds);
  Order updateStatus(Integer id, String requestedStatus);
  void delete(Integer id);
  BigDecimal averageAmountCreatedBetween(Instant from, Instant to);
}
