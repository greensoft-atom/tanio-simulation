package io.tanio.lobby.events.application;

import io.tanio.common.events.AccountStatus;
import io.tanio.common.events.AccountStatusChanged;
import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.lobby.game.application.KickResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * identity → lobby: a banned or deleted account leaves its game at once (administration.md §5, "A player cheats"). If a node that is
 * up doesn't answer and the account wasn't found elsewhere, the event fails and comes again a little later.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class AccountStatusChangedHandler implements EventHandler<AccountStatusChanged> {

    private final GameNodes nodes;

    @Override
    public Class<AccountStatusChanged> type() {
        return AccountStatusChanged.class;
    }

    @Override
    public void handle(Event event, AccountStatusChanged data) {
        if (data.getStatus() == AccountStatus.ACTIVE) {
            return; // the end of a ban: nothing to do here, the next /play works again
        }
        long accountId = event.getAggregateId();
        KickResult result = nodes.kick(accountId, data.getStatus() == AccountStatus.BANNED ? "BANNED" : "ADMIN");
        if (result.isFound()) {
            log.info("Account {} is {}: kicked on node {}", accountId, data.getStatus(), result.getFoundOn());
        } else if (!result.getFailedOn().isEmpty()) {
            throw new IllegalStateException("account " + accountId + " is " + data.getStatus() + ", but nodes " + result.getFailedOn()
                    + " didn't answer the kick");
        }
    }
}
