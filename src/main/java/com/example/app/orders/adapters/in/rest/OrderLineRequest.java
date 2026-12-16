package com.example.app.orders.adapters.in.rest;

/** Producto y cantidad que el cliente solicita en una línea REST. */
public record OrderLineRequest(Long productId, int quantity) {}
