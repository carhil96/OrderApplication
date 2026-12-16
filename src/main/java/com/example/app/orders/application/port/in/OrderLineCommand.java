package com.example.app.orders.application.port.in;

/** Identifica un producto del catálogo y la cantidad solicitada en una línea. */
public record OrderLineCommand(Long productId, int quantity) {}
