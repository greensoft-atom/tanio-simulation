package io.tanio.identity.account.application;

import io.tanio.common.events.AccountRegistered;
import io.tanio.common.events.AccountStatusChanged;
import io.tanio.common.events.Outbox;
import io.tanio.identity.account.domain.Account;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Tells the other services what happened to an account. Always part of the transaction of the change itself.
 * When lobby-service and ranking-service exist, they are added here.
 */
@Component
@RequiredArgsConstructor
class AccountEvents {

    private static final String PLAYER = "player";

    private final Outbox outbox;

    void registered(Account account) {
        outbox.publish(account.getId(), new AccountRegistered(), PLAYER);
    }

    /** Lock the account before, so that a ban and its end arrive in the right order. */
    void statusChanged(Account account) {
        outbox.publish(account.getId(), new AccountStatusChanged(account.getStatus().name()), PLAYER);
    }
}
