package com.example.app.orders.adapters.out.persistence;

import com.example.app.orders.application.port.out.Transactions;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SpringTransactions implements Transactions {
  private final TransactionTemplate read;
  private final TransactionTemplate write;
  public SpringTransactions(PlatformTransactionManager manager) {
    this.write = new TransactionTemplate(manager);
    this.read = new TransactionTemplate(manager);
    this.read.setReadOnly(true);
  }
  public <T> T read(Supplier<T> action) { return read.execute(status -> action.get()); }
  public <T> T write(Supplier<T> action) { return write.execute(status -> action.get()); }
}
