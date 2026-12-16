package com.example.app.orders.application;

import com.example.app.orders.application.port.in.CustomerUseCases;
import com.example.app.orders.application.port.out.*;
import com.example.app.orders.domain.*;
import java.util.List;
import static com.example.app.orders.domain.BusinessRuleException.Code.*;

public final class CustomerService implements CustomerUseCases {
  private final CustomerStore customers;
  private final OrderStore orders;
  private final OrderEvents events;
  private final Transactions transactions;

  public CustomerService(CustomerStore customers, OrderStore orders, OrderEvents events, Transactions transactions) {
    this.customers = customers;
    this.orders = orders;
    this.events = events;
    this.transactions = transactions;
  }
  @Override
  public List<Customer> findAll() { return transactions.read(customers::findAll); }
  @Override
  public Customer findById(Long id) {
    return transactions.read(() -> customers.findById(id).orElse(null));
  }
  @Override
  public Customer create(String name) {
    return transactions.write(() -> {
      Customer candidate = Customer.named(name);
      if (customers.findByName(name).isPresent()) {
        throw new BusinessRuleException(CONFLICT, "customer name already exists");
      }
      Customer saved = customers.save(candidate);
      events.customerChanged(saved, "CustomerCreated", saved.version(), false);
      return saved;
    });
  }
  @Override
  public Customer rename(Long id, String name) {
    return transactions.write(() -> {
      Customer.validateName(name);
      Customer customer = requireCustomer(id);
      if (customers.existsByNameAndIdNot(name, id)) {
        throw new BusinessRuleException(CONFLICT, "customer name already exists");
      }
      Customer saved = customers.save(customer.rename(name));
      events.customerChanged(saved, "CustomerRenamed", saved.version(), false);
      return saved;
    });
  }
  @Override
  public void delete(Long id) {
    transactions.write(() -> {
      Customer customer = requireCustomer(id);
      if (orders.existsByCustomerId(id)) {
        throw new BusinessRuleException(CONFLICT, "customer has orders and cannot be deleted");
      }
      events.customerChanged(customer, "CustomerDeleted", customer.version() + 1, true);
      customers.delete(id);
      return null;
    });
  }
  private Customer requireCustomer(Long id) {
    return customers.findById(id).orElseThrow(() -> new BusinessRuleException(NOT_FOUND, "customer not found"));
  }
}
