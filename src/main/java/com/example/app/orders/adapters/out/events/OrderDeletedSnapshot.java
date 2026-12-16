package com.example.app.orders.adapters.out.events;

/** Señal mínima y versionada para retirar el pedido de proyecciones asíncronas. */
public record OrderDeletedSnapshot(Integer id, long version, boolean deleted) {}
