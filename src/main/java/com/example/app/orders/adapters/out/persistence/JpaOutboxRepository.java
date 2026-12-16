package com.example.app.orders.adapters.out.persistence;

import com.example.app.orders.adapters.out.persistence.OutboxEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface JpaOutboxRepository extends JpaRepository<OutboxEventEntity, UUID> {}
