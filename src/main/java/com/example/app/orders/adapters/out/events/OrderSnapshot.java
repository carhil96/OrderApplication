package com.example.app.orders.adapters.out.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderSnapshot(Integer id, Long customerId, String customer, BigDecimal amount,
                            String status, Instant createdAt, Instant statusOrder,
                            long version, List<OrderLineSnapshot> lines) {}
