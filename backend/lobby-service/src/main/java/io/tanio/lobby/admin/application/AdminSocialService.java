package io.tanio.lobby.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.lobby.live.application.CloseCode;
import io.tanio.lobby.live.application.SocketInfo;
import io.tanio.lobby.live.application.SocketService;
import io.tanio.lobby.live.application.Sockets;
import io.tanio.lobby.social.application.FriendService;
import io.tanio.lobby.social.application.Relations;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;

/** Admin endpoints of step 3a (administration.md §4.5): notices, sockets, a player's friends. Every change has an audit row. */
@Service
@RequiredArgsConstructor
public class AdminSocialService {

    private final SocketService socketService;
    private final Sockets sockets;
    private final FriendService friends;
    private final AdminAudit audit;
    private final Transactions transactions;

    /** @return how many sockets got it */
    public int notice(AdminCall by, String text) {
        int receivers = sockets.count();
        transactions.run(() -> audit.write(by, "NOTICE", "LOBBY", "all", "text", text, "receivers", receivers));
        sockets.pushToAll("notify", new Notice("NOTICE", Collections.singletonMap("text", text)));
        return receivers;
    }

    public List<SocketInfo> sockets() {
        return socketService.list();
    }

    /** Closes the socket with 4410; the client reconnects after a minute. @return false if the player had no socket */
    public boolean closeSocket(AdminCall by, long accountId) {
        transactions.run(() -> audit.write(by, "SOCKET_CLOSE", "ACCOUNT", accountId));
        return socketService.close(accountId, CloseCode.ADMIN);
    }

    public Relations relations(long accountId) {
        return friends.relations(accountId);
    }

    /** Both get friend.removed. Removing someone who isn't a friend changes nothing but the audit. */
    public void removeFriend(AdminCall by, long accountId, long friendId) {
        transactions.run(() -> {
            audit.write(by, "FRIEND_REMOVE", "ACCOUNT", accountId, "friendId", friendId);
            friends.remove(accountId, friendId);
        });
    }

    /** The push notify {kind, data} (lobby.md §3). */
    @Value
    public static class Notice {
        String kind;
        Object data;
    }
}
