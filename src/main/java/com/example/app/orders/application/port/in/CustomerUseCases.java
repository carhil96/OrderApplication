package com.example.app.orders.application.port.in;
import com.example.app.orders.domain.Customer;
import java.util.List;

public interface CustomerUseCases {
  List<Customer> findAll();
  Customer findById(Long id);
  Customer create(String name);
  Customer rename(Long id, String name);
  void delete(Long id);
}
