package io.tanio.player.profile.application;

import io.tanio.player.economy.application.EconomyService;
import io.tanio.player.liveops.application.LoginCalendarService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.profile.domain.PlayerRepository;
import java.time.Clock;
import java.util.concurrent.ThreadLocalRandom;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Creates the player at the first request after registration, with a name like Tank48213 (D73). */
@Slf4j
@Component
class PlayerCreator {

    private static final int ATTEMPTS = 5;

    private final PlayerRepository players;
    private final EconomyService economy;
    private final LoginCalendarService calendars;
    private final TransactionTemplate transaction;
    private final Clock clock;

    PlayerCreator(PlayerRepository players, EconomyService economy, LoginCalendarService calendars,
            PlatformTransactionManager transactions, Clock clock) {
        this.players = players;
        this.economy = economy;
        this.calendars = calendars;
        this.transaction = new TransactionTemplate(transactions);
        this.clock = clock;
    }

    /**
     * Two first requests can arrive at the same moment, or the random name can be in use. In both cases the
     * database refuses the insert, and the next round looks again.
     */
    void createIfMissing(Long accountId) {
        for (int i = 0; i < ATTEMPTS; i++) {
            if (players.existsById(accountId)) {
                return;
            }
            try {
                transaction.executeWithoutResult(status -> create(accountId));
                return;
            } catch (DataIntegrityViolationException e) {
                log.info("Player {} exists already or the name is in use, trying again", accountId);
            }
        }
        throw new IllegalStateException("Could not create player " + accountId);
    }

    private void create(Long accountId) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String nickname = "Tank" + random.nextInt(10_000, 100_000);
        players.saveAndFlush(Player.create(accountId, nickname, random.nextInt(10_000), clock.instant()));
        economy.openAccount(accountId);
        calendars.start(accountId);
    }
}
