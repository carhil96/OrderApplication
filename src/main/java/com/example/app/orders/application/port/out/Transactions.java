package com.example.app.orders.application.port.out;
import java.util.function.Supplier;

/** Runs an entire use case atomically, including persistence and event storage. */
public interface Transactions {
  <T> T read(Supplier<T> action);
  <T> T write(Supplier<T> action);
}
