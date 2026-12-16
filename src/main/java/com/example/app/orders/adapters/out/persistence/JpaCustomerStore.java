package com.example.app.orders.adapters.out.persistence;

import com.example.app.orders.application.port.out.CustomerStore;
import com.example.app.orders.domain.Customer;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class JpaCustomerStore implements CustomerStore {
  private final JpaCustomerRepository customers;
  public JpaCustomerStore(JpaCustomerRepository customers) { this.customers = customers; }
  public Customer save(Customer customer) {
    CustomerEntity entity = customer.id() == null ? new CustomerEntity(customer.name())
        : customers.findById(customer.id()).orElseThrow();
    entity.rename(customer.name());
    return customers.saveAndFlush(entity).toDomain();
  }
  public Optional<Customer> findById(Long id) { return customers.findById(id).map(CustomerEntity::toDomain); }
  public Optional<Customer> findByName(String name) { return customers.findByName(name).map(CustomerEntity::toDomain); }
  public boolean existsByNameAndIdNot(String name, Long id) { return customers.existsByNameAndIdNot(name, id); }
  public List<Customer> findAll() { return customers.findAll().stream().map(CustomerEntity::toDomain).toList(); }
  public void delete(Long id) { customers.deleteById(id); customers.flush(); }
}
