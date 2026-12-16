package com.example.app.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/** One disposable PostgreSQL per test JVM; never connects to the developer's appdb. */
public abstract class PostgresIntegrationSupport {
  private static final GenericContainer<?> POSTGRES = new GenericContainer<>("postgres:17.11")
      .withImagePullPolicy(image -> false)
      .withEnv("POSTGRES_USER", "app")
      .withEnv("POSTGRES_PASSWORD", "test-password")
      .withEnv("POSTGRES_DB", "phase2_tests")
      .withCommand("postgres", "-c", "wal_level=logical")
      .withExposedPorts(5432)
      .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\n", 2));
  static { POSTGRES.start(); }

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url",
        () -> "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/phase2_tests");
    registry.add("spring.datasource.username", () -> "app");
    registry.add("spring.datasource.password", () -> "test-password");
    registry.add("spring.kafka.listener.auto-startup", () -> "false");
    registry.add("spring.boot.admin.client.enabled", () -> "false");
  }
}
