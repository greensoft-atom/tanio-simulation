package io.tanio.common.data;

import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs work in one transaction. If MySQL ends it because of a deadlock or a lock that takes too long, the whole work
 * runs again, up to 3 times (docs/backend/database.md, section 5). So the work must only change the database:
 * no HTTP call, no mail.
 */
@Slf4j
public class Transactions {

    private static final int ATTEMPTS = 3;

    private final TransactionTemplate template;

    public Transactions(PlatformTransactionManager manager) {
        template = new TransactionTemplate(manager);
    }

    public <T> T run(Supplier<T> work) {
        // Inside another transaction only the outer one can start again.
        int attempts = TransactionSynchronizationManager.isActualTransactionActive() ? 1 : ATTEMPTS;
        for (int attempt = 1; ; attempt++) {
            try {
                return template.execute(status -> work.get());
            } catch (PessimisticLockingFailureException e) {
                if (attempt >= attempts) {
                    throw e;
                }
                log.warn("Deadlock or lock timeout, attempt {} of {}: {}", attempt, attempts, e.getMessage());
            }
        }
    }

    public void run(Runnable work) {
        run(() -> {
            work.run();
            return null;
        });
    }
}
