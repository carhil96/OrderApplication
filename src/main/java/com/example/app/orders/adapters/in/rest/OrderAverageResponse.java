package com.example.app.orders.adapters.in.rest;

import java.math.BigDecimal;

/** Resultado del promedio; averageAmount es null cuando no hay pedidos. */
public record OrderAverageResponse(BigDecimal averageAmount) {}
