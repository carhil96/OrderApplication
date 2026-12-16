package com.example.app.orders.adapters.out.events;

public record CustomerSnapshot(Long id, String name, long version, boolean deleted) {}
