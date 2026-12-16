package com.example.app.orders.adapters.in.rest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/** Datos que puede proporcionar el cliente al crear un pedido. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CreateOrderRequest(String customer, List<OrderLineRequest> lines) {}
