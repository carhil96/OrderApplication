package com.example.app.orders.application.port.out;
import com.example.app.orders.domain.Customer;
import java.util.*;

public interface CustomerStore {
  Customer save(Customer customer);
  Optional<Customer> findById(Long id);
  Optional<Customer> findByName(String name);
  boolean existsByNameAndIdNot(String name, Long id);
  List<Customer> findAll();
  void delete(Long id);
}
