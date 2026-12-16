package com.example.app.security;

import com.example.app.orders.adapters.in.rest.RestOrderController;
import com.example.app.orders.domain.Order;
import com.example.app.orders.domain.Customer;
import com.example.app.orders.domain.BusinessRuleException;
import com.example.app.orders.adapters.in.rest.OrderExceptionHandler;
import com.example.app.orders.application.port.in.CreateOrderCommand;
import com.example.app.orders.application.port.in.OrderLineCommand;
import com.example.app.orders.application.port.in.OrderUseCases;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.hamcrest.Matchers.aMapWithSize;

@WebMvcTest(controllers = RestOrderController.class)
@Import({SecurityConfiguration.class, OrderExceptionHandler.class})
@EnableWebSecurity
class SecurityErrorDispatchTest {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private OrderUseCases orders;

  @MockitoBean
  private JwtDecoder jwtDecoder;

  @Test
  void allowsInternalErrorDispatchAndPreservesOriginalStatus() throws Exception {
    mockMvc.perform(get("/error").with(request -> {
          request.setDispatcherType(DispatcherType.ERROR);
          request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, HttpStatus.BAD_REQUEST.value());
          request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/api/orders");
          request.setAttribute(RequestDispatcher.ERROR_MESSAGE, "customer does not exist");
          return request;
        }))
        .andExpect(status().isBadRequest());
  }

  @ParameterizedTest
  @CsvSource({
      "INVALID_INPUT, 400, customer is required",
      "NOT_FOUND, 404, customer not found",
      "CONFLICT, 409, customer name already exists"
  })
  void preservesDomainErrorStatusAndMessage(BusinessRuleException.Code code, int httpStatus,
      String message) throws Exception {
    stubWriterToken();
    when(orders.createOrder(any(CreateOrderCommand.class)))
        .thenThrow(new BusinessRuleException(code, message));

    mockMvc.perform(post("/api/orders")
            .header("Authorization", "Bearer writer-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"customer\":\"Ada\",\"lines\":[{\"productId\":9,\"quantity\":2}]}"))
        .andExpect(status().is(httpStatus))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.status").value(httpStatus))
        .andExpect(jsonPath("$.detail").value(message));
  }

  @Test
  void createsOrdersUsingOnlyPublicInputAndReturnsTheExistingJsonShape() throws Exception {
    stubWriterToken();
    when(orders.createOrder(any(CreateOrderCommand.class))).thenReturn(sampleOrder());

    mockMvc.perform(post("/api/orders")
            .header("Authorization", "Bearer writer-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"customer":"Ada","lines":[{"productId":9,"quantity":2}],"id":999,"status":"DELIVERED",
                 "createdAt":"2000-01-01T00:00:00Z","statusOrder":"2000-01-01T00:00:00Z",
                 "version":999,"customerId":999,"customerRecord":{"id":999},"unknown":true}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", aMapWithSize(7)))
        .andExpect(jsonPath("$.id").value(42))
        .andExpect(jsonPath("$.customer").value("Ada"))
        .andExpect(jsonPath("$.amount").value(10.5))
        .andExpect(jsonPath("$.status").value("CREATED"))
        .andExpect(jsonPath("$.createdAt").value("2026-10-20T10:00:00Z"))
        .andExpect(jsonPath("$.statusOrder").value("2026-10-20T10:00:00Z"))
        .andExpect(jsonPath("$.lines").isEmpty())
        .andExpect(jsonPath("$.version").doesNotExist())
        .andExpect(jsonPath("$.customerId").doesNotExist())
        .andExpect(jsonPath("$.customerRecord").doesNotExist());

    verify(orders).createOrder(new CreateOrderCommand("Ada", List.of(new OrderLineCommand(9L, 2))));
  }

  @Test
  void listsOrdersWithoutExposingCustomerRecordsOrVersions() throws Exception {
    stubToken("reader-token", "ORDER_READ");
    when(orders.findAll()).thenReturn(List.of(sampleOrder()));

    mockMvc.perform(get("/api/orders").header("Authorization", "Bearer reader-token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0]", aMapWithSize(7)))
        .andExpect(jsonPath("$[0].customer").value("Ada"))
        .andExpect(jsonPath("$[0].version").doesNotExist())
        .andExpect(jsonPath("$[0].customerId").doesNotExist())
        .andExpect(jsonPath("$[0].customerRecord").doesNotExist());
  }

  @Test
  void delegatesAverageRangeAndPreservesTheResponseContract() throws Exception {
    stubToken("reader-token", "ORDER_READ");
    Instant from = Instant.parse("2026-10-01T00:00:00Z");
    Instant to = Instant.parse("2026-11-01T00:00:00Z");
    when(orders.averageAmountCreatedBetween(from, to)).thenReturn(new BigDecimal("17.25"));

    mockMvc.perform(post("/api/orders/average-amount")
            .header("Authorization", "Bearer reader-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"from\":\"2026-10-01T00:00:00Z\",\"to\":\"2026-11-01T00:00:00Z\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", aMapWithSize(1)))
        .andExpect(jsonPath("$.averageAmount").value(17.25));

    verify(orders).averageAmountCreatedBetween(from, to);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "{}",
      "{\"from\":\"2026-10-01T00:00:00Z\"}",
      "{\"to\":\"2026-11-01T00:00:00Z\"}",
      "{\"from\":\"2026-10-01T00:00:00Z\",\"to\":\"2026-10-01T00:00:00Z\"}",
      "{\"from\":\"2026-11-01T00:00:00Z\",\"to\":\"2026-10-01T00:00:00Z\"}"
  })
  void rejectsInvalidAverageRangesBeforeCallingThePort(String request) throws Exception {
    stubToken("reader-token", "ORDER_READ");

    mockMvc.perform(post("/api/orders/average-amount")
            .header("Authorization", "Bearer reader-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content(request))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(orders);
  }

  private Order sampleOrder() {
    Instant createdAt = Instant.parse("2026-10-20T10:00:00Z");
    return new Order(42, new Customer(21L, "Ada", 5L), new BigDecimal("10.50"), "CREATED",
        createdAt, createdAt, 7L);
  }

  @Test
  void deniesDirectRequestToErrorEndpoint() throws Exception {
    stubWriterToken();

    mockMvc.perform(get("/error").header("Authorization", "Bearer writer-token"))
        .andExpect(status().isForbidden());
  }

  @Test
  void returnsBadRequestWhenOrderReferencesUnknownCustomer() throws Exception {
    stubWriterToken();
    when(orders.createOrder(any(CreateOrderCommand.class))).thenThrow(
        new BusinessRuleException(BusinessRuleException.Code.INVALID_INPUT, "customer does not exist"));

    mockMvc.perform(post("/api/orders")
            .header("Authorization", "Bearer writer-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"customer\":\"Missing Customer\",\"lines\":[{\"productId\":9,\"quantity\":1}]}"))
        .andExpect(status().isBadRequest());
  }

  private void stubWriterToken() {
    stubToken("writer-token", "ORDER_WRITE");
  }

  private void stubToken(String token, String role) {
    when(jwtDecoder.decode(token)).thenReturn(Jwt.withTokenValue(token)
        .header("alg", "RS256")
        .claim("sub", "test-user")
        .claim("realm_access", Map.of("roles", List.of(role)))
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(300))
        .build());
  }
}
