package com.example.app.orders.domain;

import static com.example.app.orders.domain.BusinessRuleException.Code.INVALID_INPUT;

public record Customer(Long id, String name, long version) {
  public static Customer named(String name) {
    validateName(name);
    return new Customer(null, name, 0);
  }
  public Customer rename(String name) {
    validateName(name);
    return new Customer(id, name, version);
  }
  public static void validateName(String name) {
    if (name == null || name.isBlank() || name.length() > 200) {
      throw new BusinessRuleException(INVALID_INPUT,
          "customer name must contain non-whitespace text and be at most 200 characters");
    }
  }
}
