package com.example.app.orders.adapters.out.events;

import java.math.BigDecimal;

/** Datos de la línea que se conservan en el evento de un pedido. */
public record OrderLineSnapshot(Long productId, int quantity, String productName, BigDecimal unitPrice) {}
