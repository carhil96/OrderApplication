package com.example.app.orders.adapters.out.persistence;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaCustomerRepository extends JpaRepository<CustomerEntity, Long> {
  Optional<CustomerEntity> findByName(String name);
  boolean existsByNameAndIdNot(String name, Long id);
}
