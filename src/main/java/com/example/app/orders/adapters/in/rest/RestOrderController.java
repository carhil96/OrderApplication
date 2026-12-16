package com.example.app.orders.adapters.in.rest;

import com.example.app.orders.application.port.in.CreateOrderCommand;
import com.example.app.orders.application.port.in.OrderLineCommand;
import com.example.app.orders.application.port.in.OrderUseCases;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class RestOrderController {
  private final OrderUseCases orders;

  /** Recibe el puerto de entrada para crear y consultar pedidos. */
  public RestOrderController(OrderUseCases orders) {
    this.orders = orders;
  }

  /** Crea un pedido y devuelve el pedido guardado. */
  @PostMapping
  public ResponseEntity<OrderResponse> create(@RequestBody CreateOrderRequest request) {
    return ResponseEntity.ok(OrderResponse.from(orders.createOrder(
        new CreateOrderCommand(request.customer(), request.lines() == null ? null : request.lines().stream()
            .map(line -> line == null ? null : new OrderLineCommand(line.productId(), line.quantity())).toList()))));
  }

  /** Elimina el pedido, sus líneas y publica el tombstone transaccional. */
  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable Integer id) {
    orders.delete(id);
  }

  /** Devuelve todos los pedidos guardados. */
  @GetMapping
  public List<OrderResponse> list() {
    return orders.findAll().stream().map(OrderResponse::from).toList();
  }

  /** Calcula el promedio de los importes en el intervalo [from, to). */
  @PostMapping("/average-amount")
  public OrderAverageResponse averageAmount(@RequestBody OrderAverageRequest request) {
    if (request.from() == null || request.to() == null || !request.from().isBefore(request.to())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "from and to are required and from must be before to");
    }
    return new OrderAverageResponse(orders.averageAmountCreatedBetween(request.from(), request.to()));
  }
}
