package com.example.app.orders.application.port.in;
import java.util.List;

/** Datos necesarios para crear un pedido con cliente y una o más líneas de producto. */
public record CreateOrderCommand(String customer, List<OrderLineCommand> lines) {}
