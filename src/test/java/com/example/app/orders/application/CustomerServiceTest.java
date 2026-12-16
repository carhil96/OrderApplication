package com.example.app.orders.application;

import com.example.app.orders.application.port.out.*;
import com.example.app.orders.domain.*;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import java.util.function.Supplier;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerServiceTest {
  private final CustomerStore customers = mock(CustomerStore.class);
  private final OrderStore orders = mock(OrderStore.class);
  private final OrderEvents events = mock(OrderEvents.class);
  private final CustomerService service = new CustomerService(customers, orders, events, new Transactions() {
    public <T> T read(Supplier<T> action) { return action.get(); }
    public <T> T write(Supplier<T> action) { return action.get(); }
  });

  @Test
  void rejectsBlankOrTooLongNames() {
    for (String name : new String[]{"", "  ", "x".repeat(201)}) {
      assertEquals(BusinessRuleException.Code.INVALID_INPUT,
          assertThrows(BusinessRuleException.class, () -> service.create(name)).code());
    }
    verifyNoInteractions(customers, events);
  }

  @Test
  void cannotDeleteCustomerWithOrders() {
    when(customers.findById(7L)).thenReturn(Optional.of(new Customer(7L, "Ada", 2)));
    when(orders.existsByCustomerId(7L)).thenReturn(true);
    assertEquals(BusinessRuleException.Code.CONFLICT,
        assertThrows(BusinessRuleException.class, () -> service.delete(7L)).code());
    verify(customers, never()).delete(7L);
    verifyNoInteractions(events);
  }

  @Test
  void deletionPublishesTheNextVersion() {
    Customer customer = new Customer(7L, "Ada", 2);
    when(customers.findById(7L)).thenReturn(Optional.of(customer));
    service.delete(7L);
    verify(events).customerChanged(customer, "CustomerDeleted", 3, true);
    verify(customers).delete(7L);
  }
}
