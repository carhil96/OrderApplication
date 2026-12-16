package com.example.app.orders.configuration;

import com.example.app.orders.application.*;
import com.example.app.orders.application.port.in.*;
import com.example.app.orders.application.port.out.*;
import com.example.app.products.application.port.in.ProductCatalog;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OrdersConfiguration {
  @Bean Clock ordersClock() { return Clock.systemUTC(); }
  @Bean OrderUseCases orderUseCases(OrderStore orders, CustomerStore customers, OrderEvents events,
      Transactions transactions, Clock clock, ProductCatalog products) {
    return new OrderService(orders, customers, events, transactions, clock, products);
  }
  @Bean CustomerUseCases customerUseCases(CustomerStore customers, OrderStore orders,
      OrderEvents events, Transactions transactions) {
    return new CustomerService(customers, orders, events, transactions);
  }
}
