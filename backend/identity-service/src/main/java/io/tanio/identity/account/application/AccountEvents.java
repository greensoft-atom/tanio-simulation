package io.tanio.identity.account.application;

import io.tanio.common.events.AccountRegistered;
import io.tanio.common.events.AccountStatusChanged;
import io.tanio.common.events.Outbox;
import io.tanio.identity.account.domain.Account;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Tells the other services what happened to an account. Always part of the transaction of the change itself.
 * ranking-service isn't a receiver: it learns of a ban through ProfileChanged of player-service (ranking.md §6).
 */
@Component
@RequiredArgsConstructor
class AccountEvents {

    private static final String PLAYER = "player";
    /** A banned or deleted account leaves its game at once. */
    private static final String LOBBY = "lobby";

    private final Outbox outbox;

    void registered(Account account) {
        outbox.publish(account.getId(), new AccountRegistered(), PLAYER);
    }

    /** Lock the account before, so that a ban and its end arrive in the right order. */
    void statusChanged(Account account) {
        outbox.publish(account.getId(), new AccountStatusChanged(account.getStatus()), PLAYER, LOBBY);
    }
}
