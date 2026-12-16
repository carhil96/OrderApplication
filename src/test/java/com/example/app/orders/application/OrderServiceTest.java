package com.example.app.orders.application;

import com.example.app.orders.application.port.in.CreateOrderCommand;
import com.example.app.orders.application.port.in.OrderLineCommand;
import com.example.app.products.application.port.in.ProductCatalog;
import com.example.app.products.application.port.in.ProductSnapshot;
import com.example.app.orders.application.port.out.*;
import com.example.app.orders.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class OrderServiceTest {
  private final OrderStore orders = mock(OrderStore.class);
  private final CustomerStore customers = mock(CustomerStore.class);
  private final OrderEvents events = mock(OrderEvents.class);
  private final ProductCatalog products = mock(ProductCatalog.class);
  private final Instant now = Instant.parse("2026-12-15T12:00:00Z");
  private final OrderService service = new OrderService(orders, customers, events,
      new Transactions() {
        public <T> T read(Supplier<T> action) { return action.get(); }
        public <T> T write(Supplier<T> action) { return action.get(); }
      }, Clock.fixed(now, ZoneOffset.UTC), products);
  private final Customer ada = new Customer(1L, "Ada", 0);

  @Test
  void createsAnOrderAndPublishesThePersistedVersionWithoutSpring() {
    when(customers.findByName("Ada")).thenReturn(Optional.of(ada));
    when(products.findByIds(Set.of(9L))).thenReturn(List.of(
        new ProductSnapshot(9L, "Widget", new BigDecimal("5.25"))));
    OrderLine line = new OrderLine(9L, 2, "Widget", new BigDecimal("5.25"));
    Order saved = new Order(42, ada, new BigDecimal("10.50"), "CREATED", now, now, 0, List.of(line));
    when(orders.save(any())).thenReturn(saved);
    assertEquals(saved, service.createOrder(new CreateOrderCommand("Ada", List.of(new OrderLineCommand(9L, 2)))));
    verify(orders).save(new Order(null, ada, saved.amount(), "CREATED", now, now, 0, List.of(line)));
    verify(events).orderChanged(saved, "OrderCreated");
  }

  @Test
  void rejectsUnknownCustomerBeforeWritingAnything() {
    when(customers.findByName("missing")).thenReturn(Optional.empty());
    BusinessRuleException error = assertThrows(BusinessRuleException.class,
        () -> service.createOrder(new CreateOrderCommand("missing", List.of(new OrderLineCommand(9L, 1)))));
    assertEquals(BusinessRuleException.Code.INVALID_INPUT, error.code());
    assertEquals("customer does not exist", error.getMessage());
    verifyNoInteractions(orders, events);
  }

  @Test
  void rejectsOrdersWithoutLinesOrWithNonPositiveQuantity() {
    assertEquals(BusinessRuleException.Code.INVALID_INPUT,
        assertThrows(BusinessRuleException.class,
            () -> service.createOrder(new CreateOrderCommand("Ada", List.of()))).code());
    assertEquals(BusinessRuleException.Code.INVALID_INPUT,
        assertThrows(BusinessRuleException.class,
            () -> service.createOrder(new CreateOrderCommand("Ada", List.of(new OrderLineCommand(9L, 0)))))
            .code());
    verifyNoInteractions(customers, products, orders, events);
  }

  @Test
  void rejectsProductsMissingFromTheCatalog() {
    when(customers.findByName("Ada")).thenReturn(Optional.of(ada));
    when(products.findByIds(Set.of(9L))).thenReturn(List.of());
    BusinessRuleException error = assertThrows(BusinessRuleException.class,
        () -> service.createOrder(new CreateOrderCommand("Ada", List.of(new OrderLineCommand(9L, 1)))));
    assertEquals(BusinessRuleException.Code.NOT_FOUND, error.code());
    verifyNoInteractions(orders, events);
  }

  @Test
  void deletesAnOrderAndWritesANewerDeletionEvent() {
    Order existing = new Order(42, ada, BigDecimal.TEN, "CREATED", now, now, 7L);
    when(orders.findById(42)).thenReturn(Optional.of(existing));

    service.delete(42);

    verify(events).orderDeleted(existing, 8L);
    verify(orders).delete(42);
  }

  @Test
  void deliversOnlyCreatedOrdersAndPublishesTheSavedVersion() {
    Order existing = new Order(42, ada, BigDecimal.TEN, "CREATED", now.minusSeconds(30), now.minusSeconds(30), 3);
    Order persisted = new Order(42, ada, BigDecimal.TEN, "DELIVERED", existing.createdAt(), now, 4);
    when(orders.findById(42)).thenReturn(Optional.of(existing));
    when(orders.save(any())).thenReturn(persisted);
    assertEquals(persisted, service.updateStatus(42, "DELIVERED"));
    verify(events).orderChanged(persisted, "OrderStatusChanged");
    assertEquals(existing.createdAt(), persisted.createdAt());
  }

  @Test
  void rejectsRepeatedDeliveryWithoutEvent() {
    when(orders.findById(42)).thenReturn(Optional.of(new Order(42, ada, BigDecimal.TEN, "DELIVERED", now, now, 1)));
    BusinessRuleException error = assertThrows(BusinessRuleException.class, () -> service.updateStatus(42, "DELIVERED"));
    assertEquals(BusinessRuleException.Code.CONFLICT, error.code());
    verify(orders, never()).save(any());
    verifyNoInteractions(events);
  }

  @Test
  void loadsAllCustomerOrdersInOneBatchAndKeepsEmptyGroups() {
    Order order = new Order(1, ada, BigDecimal.TEN, "CREATED", now, now, 0);
    when(orders.findByCustomerIds(Set.of(1L, 2L))).thenReturn(List.of(order));
    assertEquals(Map.of(1L, List.of(order), 2L, List.of()),
        service.findOrdersByCustomerIds(Set.of(1L, 2L)));
    verify(orders).findByCustomerIds(Set.of(1L, 2L));
  }

  @Test
  void emptyBatchDoesNotQueryPersistence() {
    assertEquals(Map.of(), service.findOrdersByCustomerIds(Set.of()));
    verifyNoInteractions(orders);
  }

  @Test
  void missingOrderAndInvalidTransitionKeepTheirDistinctErrors() {
    assertEquals(BusinessRuleException.Code.INVALID_INPUT,
        assertThrows(BusinessRuleException.class, () -> service.updateStatus(42, "CREATED")).code());
    when(orders.findById(42)).thenReturn(Optional.empty());
    assertEquals(BusinessRuleException.Code.NOT_FOUND,
        assertThrows(BusinessRuleException.class, () -> service.updateStatus(42, "DELIVERED")).code());
  }
}
