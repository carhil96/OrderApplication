package com.example.app.orders.adapters.in.graphql;

import com.example.app.orders.domain.Order;
import com.example.app.orders.application.port.in.CreateOrderCommand;
import com.example.app.orders.application.port.in.OrderLineCommand;
import com.example.app.orders.application.port.in.OrderUseCases;
import com.example.app.util.DateTimeUtils;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;
import org.springframework.security.access.prepost.PreAuthorize;

import java.math.BigDecimal;
import java.util.List;

/**
 * Adaptador GraphQL para operaciones de Order.
 */
@Controller
public class OrderResolver {

  /** Entrada GraphQL con el producto y cantidad solicitada en una línea. */
  public record OrderLineInput(Long productId, int quantity) {}

  private final OrderUseCases service;

  /** Recibe el puerto de entrada usado por las operaciones GraphQL. */
  public OrderResolver(OrderUseCases service) {
    this.service = service;
  }

  /** Devuelve todos los pedidos para la consulta GraphQL `orders`. */
  @QueryMapping
  @PreAuthorize("hasAuthority('ORDER_READ')")
  public List<Order> orders() {
    return service.findAll();
  }

  /** Busca un pedido por identificador; devuelve null si no existe. */
  @QueryMapping
  @PreAuthorize("hasAuthority('ORDER_READ')")
  public Order orderById(@Argument Integer id) {
    return service.findById(id);
  }

  /** Crea un pedido con el cliente y las líneas de producto recibidas. */
  @MutationMapping
  @PreAuthorize("hasAuthority('ORDER_WRITE')")
  public Order createOrder(@Argument String customer, @Argument List<OrderLineInput> lines) {
    return service.createOrder(new CreateOrderCommand(customer, lines == null ? null : lines.stream()
        .map(line -> line == null ? null : new OrderLineCommand(line.productId(), line.quantity())).toList()));
  }

  /** Elimina el pedido y solicita la propagación de su tombstone. */
  @MutationMapping
  @PreAuthorize("hasAuthority('ORDER_WRITE')")
  public boolean deleteOrder(@Argument Integer id) {
    service.delete(id);
    return true;
  }

  /** Cambia únicamente el estado según la transición permitida por el servicio. */
  @MutationMapping
  @PreAuthorize("hasAuthority('ORDER_WRITE')")
  public Order updateOrderStatus(@Argument Integer id, @Argument OrderStatus status) {
    return service.updateStatus(id, status.name());
  }

  @SchemaMapping(typeName = "Order", field = "customer")
  public String customer(Order order) {
    return order.customer() == null ? null : order.customer().name();
  }

  /** Serializa el instante como texto, según el contrato SDL aprobado. */
  @SchemaMapping(typeName = "Order", field = "createdAt")
  public String createdAt(Order order) {
    return DateTimeUtils.toIsoString(order.createdAt());
  }

  /** Serializa el instante como texto, según el contrato SDL aprobado. */
  @SchemaMapping(typeName = "Order", field = "statusOrder")
  public String statusOrder(Order order) {
    return DateTimeUtils.toIsoString(order.statusOrder());
  }
}
