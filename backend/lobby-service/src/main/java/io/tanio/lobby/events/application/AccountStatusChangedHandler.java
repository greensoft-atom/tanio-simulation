package io.tanio.lobby.events.application;

import io.tanio.common.events.AccountStatus;
import io.tanio.common.events.AccountStatusChanged;
import io.tanio.common.events.Event;
import io.tanio.common.events.EventHandler;
import io.tanio.lobby.game.application.GameNodes;
import io.tanio.lobby.game.application.KickResult;
import io.tanio.lobby.guild.application.GuildService;
import io.tanio.lobby.live.application.CloseCode;
import io.tanio.lobby.live.application.SocketService;
import io.tanio.lobby.social.application.FriendService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * identity → lobby: a banned or deleted account leaves its game at once and gets no new ticket (administration.md §5, "A player
 * cheats"; D132). A node that doesn't answer the kick now kicks the account at its next poll, so this never fails. Its lobby socket
 * is closed with 4403 (lobby.md §2); a deleted account also leaves every friend list, request and block (§8), and its guild
 * (guild.md §6).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class AccountStatusChangedHandler implements EventHandler<AccountStatusChanged> {

    private final GameNodes nodes;
    private final SocketService sockets;
    private final FriendService friends;
    private final GuildService guilds;

    @Override
    public Class<AccountStatusChanged> type() {
        return AccountStatusChanged.class;
    }

    @Override
    public void handle(Event event, AccountStatusChanged data) {
        long accountId = event.getAggregateId();
        if (data.getStatus() == AccountStatus.ACTIVE) {
            nodes.unblock(accountId); // the end of a ban: the next /play works again
            return;
        }
        KickResult result;
        try {
            result = nodes.block(accountId, data.getStatus() == AccountStatus.BANNED ? "BANNED" : "ADMIN");
        } finally {
            sockets.close(accountId, CloseCode.BANNED); // after the mark of block(): a socket that opens later sees it
        }
        if (data.getStatus() == AccountStatus.DELETED) { // after the calls to the nodes, so no row is locked while they answer
            guilds.accountDeleted(accountId); // the guild row first (database.md §5)
            friends.accountDeleted(accountId);
        }
        log.info("Account {} is {}: kicked on nodes {}{}", accountId, data.getStatus(), result.getFoundOn(),
                result.getFailedOn().isEmpty() ? "" : "; nodes " + result.getFailedOn() + " didn't answer, their polls kick it");
    }
}
