package io.tanio.player.me.application;

import io.tanio.player.liveops.application.LoginCalendarService;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.shop.application.LoadoutService;
import io.tanio.player.wallet.application.WalletService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates the player at the event AccountRegistered or at the first request, whichever comes first (D73).
 * All rows of a new player are one transaction.
 */
@Slf4j
@Component
class PlayerCreator {

    private static final int ATTEMPTS = 5;

    private final ProfileService profiles;
    private final WalletService wallets;
    private final LoadoutService loadouts;
    private final LoginCalendarService calendars;
    private final TransactionTemplate transaction;

    PlayerCreator(ProfileService profiles, WalletService wallets, LoadoutService loadouts, LoginCalendarService calendars,
            PlatformTransactionManager transactions) {
        this.profiles = profiles;
        this.wallets = wallets;
        this.loadouts = loadouts;
        this.calendars = calendars;
        this.transaction = new TransactionTemplate(transactions);
        // An own transaction, also inside the transaction of an event: after a refused insert it can't be used any more.
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Two first requests can arrive at the same moment, or the random name can be in use. In both cases the
     * database refuses the insert, and the next round looks again.
     */
    void createIfMissing(Long accountId) {
        for (int i = 0; i < ATTEMPTS; i++) {
            if (profiles.exists(accountId)) {
                return;
            }
            try {
                transaction.executeWithoutResult(status -> {
                    profiles.create(accountId);
                    wallets.open(accountId);
                    loadouts.createStandard(accountId);
                    calendars.start(accountId);
                });
                return;
            } catch (DataIntegrityViolationException e) {
                log.info("Player {} exists already or the name is in use, trying again", accountId);
            }
        }
        throw new IllegalStateException("Could not create player " + accountId);
    }
}
