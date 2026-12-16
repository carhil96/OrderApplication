package com.example.app.orders.application.port.out;
import com.example.app.orders.domain.Customer;
import com.example.app.orders.domain.Order;

/** Events must be stored in the same transaction as the aggregate change. */
public interface OrderEvents {
  void orderChanged(Order order, String eventType);
  void orderDeleted(Order order, long deletionVersion);
  void customerChanged(Customer customer, String eventType, long version, boolean deleted);
}
