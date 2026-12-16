package com.example.app.orders.adapters.out.events;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

public record OutboxPayload(String eventType, String aggregateId, long aggregateVersion,
                            Instant occurredAt, JsonNode data) {}
