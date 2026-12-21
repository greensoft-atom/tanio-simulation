package io.tanio.common.data;

import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The only place that starts a transaction. If MySQL ends it because of a deadlock or a lock that takes too long, the
 * whole work runs again, up to 3 times (docs/backend/database.md, section 5). So the work must only change the
 * database: no HTTP call, no mail. A method that is always a part of a bigger change doesn't use this class, but
 * {@code @Transactional(propagation = Propagation.MANDATORY)}.
 */
@Slf4j
public class Transactions {

    private static final int ATTEMPTS = 3;

    private final TransactionTemplate template;
    private final TransactionTemplate separate;

    public Transactions(PlatformTransactionManager manager) {
        template = new TransactionTemplate(manager);
        separate = new TransactionTemplate(manager);
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Everything in the work happens, or nothing. Any exception undoes it. */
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

    /**
     * An own transaction, also inside another one. Only for work that the database may refuse without ending the outer
     * change. It needs a second connection, so don't use it for anything that happens often.
     */
    public void runSeparately(Runnable work) {
        separate.executeWithoutResult(status -> work.run());
    }
}
