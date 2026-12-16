package com.example.app.graphql;

import com.example.app.orders.adapters.in.graphql.OrderResolver;
import com.example.app.orders.adapters.in.graphql.CustomerResolver;
import com.example.app.orders.adapters.in.graphql.GraphQlExceptionResolver;
import org.springframework.context.annotation.Import;
import com.example.app.orders.domain.Order;
import com.example.app.orders.domain.OrderLine;
import com.example.app.orders.application.port.in.CreateOrderCommand;
import com.example.app.orders.domain.Customer;
import com.example.app.orders.domain.BusinessRuleException;
import com.example.app.orders.application.port.in.CustomerUseCases;
import com.example.app.orders.application.port.in.OrderUseCases;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.assertj.core.api.Assertions.assertThat;

@GraphQlTest(controllers = {OrderResolver.class, CustomerResolver.class})
@Import(GraphQlExceptionResolver.class)
class OrderResolverGraphQlTest {

  @Autowired
  private GraphQlTester graphQlTester;

  @MockitoBean
  private OrderUseCases orders;

  @MockitoBean
  private CustomerUseCases customers;

  /** Comprueba que la consulta GraphQL devuelve los pedidos existentes. */
  @Test
  void returnsOrdersThroughTheExistingQueryContract() {
    Order order = order("Ada", new BigDecimal("10.50"));
    when(orders.findAll()).thenReturn(List.of(order));

    graphQlTester.document("{ orders { customer amount status } }")
        .execute()
        .path("orders[0].customer").matchesJson("\"Ada\"")
        .path("orders[0].status").matchesJson("\"CREATED\"");
  }

  /** Comprueba que la mutación GraphQL crea y devuelve un pedido. */
  @Test
  void createsOrdersThroughTheExistingMutationContract() {
    OrderLine line = new OrderLine(9L, 2, "Widget", new BigDecimal("5.25"));
    when(orders.createOrder(any(CreateOrderCommand.class)))
        .thenReturn(new Order(42, customer(1L, "Ada"), new BigDecimal("10.50"), "CREATED",
            Instant.parse("2026-10-20T10:00:00Z"), Instant.parse("2026-10-20T10:00:00Z"), 7L, List.of(line)));

    graphQlTester.document("mutation { createOrder(customer: \"Ada\", lines: [{productId: 9, quantity: 2}]) { customer amount status lines { productId quantity productName unitPrice } } }")
        .execute()
        .path("createOrder.customer").matchesJson("\"Ada\"")
        .path("createOrder.status").matchesJson("\"CREATED\"")
        .path("createOrder.lines[0].productName").matchesJson("\"Widget\"")
        .path("createOrder.lines[0].unitPrice").matchesJson("5.25");

    verify(orders).createOrder(argThat(command -> "Ada".equals(command.customer())
        && command.lines().size() == 1 && command.lines().getFirst().productId() == 9L
        && command.lines().getFirst().quantity() == 2));
  }

  @Test
  void batchesOrdersForAllCustomersInOneDataLoaderCall() {
    Customer first = customer(1L, "Ada");
    Customer second = customer(2L, "Grace");
    Customer third = customer(3L, "Katherine");
    when(customers.findAll()).thenReturn(List.of(first, second, third));
    when(orders.findOrdersByCustomerIds(Set.of(1L, 2L, 3L))).thenReturn(Map.of(
        1L, List.of(order("Ada", new BigDecimal("10.50"))),
        2L, List.of(order("Grace", new BigDecimal("20.00"))),
        3L, List.of()));

    graphQlTester.document("{ customers { id name orders { amount customer } } }")
        .execute()
        .path("customers[0].name").matchesJson("\"Ada\"")
        .path("customers[0].orders[0].customer").matchesJson("\"Ada\"")
        .path("customers[1].orders[0].amount").matchesJson("20.0")
        .path("customers[2].orders").matchesJson("[]");

    // Las tres relaciones anidadas se resuelven con una única llamada al puerto batch.
    verify(orders).findOrdersByCustomerIds(Set.of(1L, 2L, 3L));
    verifyNoMoreInteractions(orders);
  }

  @Test
  void createsRenamesAndDeletesCustomersThroughGraphQlMutations() {
    Customer created = customer(3L, "Katherine");
    when(customers.create("Katherine")).thenReturn(created);
    when(customers.rename(3L, "Katherine Johnson"))
        .thenReturn(new Customer(3L, "Katherine Johnson", 1L));

    graphQlTester.document("mutation { createCustomer(name: \"Katherine\") { id name } }")
        .execute()
        .path("createCustomer.name").matchesJson("\"Katherine\"");
    graphQlTester.document("mutation { updateCustomerName(id: 3, name: \"Katherine Johnson\") { name } }")
        .execute()
        .path("updateCustomerName.name").matchesJson("\"Katherine Johnson\"");
    graphQlTester.document("mutation { deleteCustomer(id: 3) }")
        .execute()
        .path("deleteCustomer").entity(Boolean.class).isEqualTo(true);

    verify(customers).delete(3L);
  }

  @Test
  void updatesOrderStatusThroughTheGraphQlEnumContract() {
    Order updated = new Order(42, customer(1L, "Ada"), new BigDecimal("10.50"), "DELIVERED",
        Instant.parse("2026-10-20T10:00:00Z"), Instant.parse("2026-10-21T11:30:00Z"), 1L);
    when(orders.updateStatus(42, "DELIVERED")).thenReturn(updated);

    graphQlTester.document("mutation { updateOrderStatus(id: 42, status: DELIVERED) { status createdAt statusOrder } }")
        .execute()
        .path("updateOrderStatus.status").matchesJson("\"DELIVERED\"")
        .path("updateOrderStatus.createdAt").matchesJson("\"2026-10-20T10:00:00Z\"")
        .path("updateOrderStatus.statusOrder").matchesJson("\"2026-10-21T11:30:00Z\"");
  }

  @Test
  void deletesAnOrderThroughGraphQl() {
    graphQlTester.document("mutation { deleteOrder(id: 42) }")
        .execute().path("deleteOrder").entity(Boolean.class).isEqualTo(true);
    verify(orders).delete(42);
  }

  @ParameterizedTest
  @CsvSource({
      "INVALID_INPUT, BAD_REQUEST, 400, only CREATED to DELIVERED is supported",
      "NOT_FOUND, NOT_FOUND, 404, order not found",
      "CONFLICT, CONFLICT, 409, order is already DELIVERED"
  })
  void mapsOrderDomainErrorsToTheExistingGraphQlContract(BusinessRuleException.Code domainCode,
      String graphQlCode, int httpStatus, String message) {
    when(orders.updateStatus(42, "DELIVERED"))
        .thenThrow(new BusinessRuleException(domainCode, message));

    graphQlTester.document("mutation { updateOrderStatus(id: 42, status: DELIVERED) { id } }")
        .execute().errors().satisfy(errors -> {
          assertThat(errors).hasSize(1);
          assertThat(errors.getFirst().getMessage()).isEqualTo(message);
          assertThat(errors.getFirst().getExtensions())
              .containsEntry("code", graphQlCode).containsEntry("httpStatus", httpStatus);
        });
  }

  @Test
  void mapsCustomerDomainErrorsIncludingWrappedCauses() {
    when(customers.rename(3L, "Ada")).thenThrow(new IllegalStateException("wrapped",
        new BusinessRuleException(BusinessRuleException.Code.CONFLICT, "customer name already exists")));

    graphQlTester.document("mutation { updateCustomerName(id: 3, name: \"Ada\") { id } }")
        .execute().errors().satisfy(errors -> {
          assertThat(errors).hasSize(1);
          assertThat(errors.getFirst().getMessage()).isEqualTo("customer name already exists");
          assertThat(errors.getFirst().getExtensions())
              .containsEntry("code", "CONFLICT").containsEntry("httpStatus", 409);
        });
  }

  @Test
  void retainsResponseStatusExceptionMappingForAdapterValidation() {
    when(customers.create(" ")).thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
        "customer name must contain non-whitespace text and be at most 200 characters"));

    graphQlTester.document("mutation { createCustomer(name: \" \") { id } }")
        .execute().errors().satisfy(errors -> {
          assertThat(errors).hasSize(1);
          assertThat(errors.getFirst().getMessage())
              .isEqualTo("customer name must contain non-whitespace text and be at most 200 characters");
          assertThat(errors.getFirst().getExtensions())
              .containsEntry("code", "BAD_REQUEST").containsEntry("httpStatus", 400);
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{ orders { version } }",
      "{ orders { customerId } }",
      "{ orders { customerRecord { id } } }",
      "{ orders { customer { id name version } } }",
      "{ customers { version } }"
  })
  void keepsInternalCustomerAndVersionFieldsOutOfTheSchema(String query) {
    graphQlTester.document(query).execute().errors().satisfy(errors -> assertThat(errors).isNotEmpty());

    verifyNoInteractions(orders, customers);
  }

  @Test
  void returnsNullForMissingOrdersAndCustomers() {
    graphQlTester.document("{ orderById(id: 404) { id } customerById(id: 404) { id } }")
        .execute()
        .path("orderById").valueIsNull()
        .path("customerById").valueIsNull();
  }

  private Customer customer(Long id, String name) {
    return new Customer(id, name, 5L);
  }

  /** Construye un pedido de ejemplo para las pruebas GraphQL. */
  private Order order(String customer, BigDecimal amount) {
    return new Order(42, customer(1L, customer), amount, "CREATED",
        Instant.parse("2026-10-20T10:00:00Z"), Instant.parse("2026-10-20T10:00:00Z"), 7L);
  }
}
