package io.tanio.lobby.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.lobby.live.application.CloseCode;
import io.tanio.lobby.live.application.PartyService;
import io.tanio.lobby.live.application.SquadService;
import io.tanio.lobby.live.application.SocketInfo;
import io.tanio.lobby.live.application.SocketService;
import io.tanio.lobby.live.application.Sockets;
import io.tanio.lobby.social.application.CatalogService;
import io.tanio.lobby.social.application.FriendService;
import io.tanio.lobby.social.application.Relations;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;

/**
 * Admin endpoints of the social part of the lobby (administration.md §4.5): notices, sockets, a player's friends (3a); the chat
 * catalog and parties (3b); the Guild War squads (4g). Every change has an audit row.
 */
@Service
@RequiredArgsConstructor
public class AdminSocialService {

    private final SocketService socketService;
    private final Sockets sockets;
    private final FriendService friends;
    private final PartyService parties;
    private final SquadService squads;
    private final CatalogService catalog;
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

    /**
     * Switches a phrase or emote on or off; the lobby uses the new catalog at once, the phones see the new version in their next
     * hello. @param kind phrases or emotes
     * @return false if there is no such entry
     */
    public boolean setCatalogEntry(AdminCall by, String kind, int id, boolean enabled) {
        boolean found = transactions.run(() -> {
            if (!catalog.setEnabled(kind, id, enabled)) {
                return false;
            }
            audit.write(by, "CATALOG_CHANGE", targetType(kind), id, "enabled", enabled);
            return true;
        });
        catalog.changed();
        return found;
    }

    private static String targetType(String kind) {
        switch (kind) {
            case "phrases":
                return "CHAT_PHRASE";
            case "emotes":
                return "EMOTICON";
            default:
                return "GUILD_COMMAND";
        }
    }

    public List<PartyService.PartyInfo> parties() {
        return parties.list();
    }

    /** Every member gets party.gone with BROKEN. @return false if there is no such party */
    public boolean breakParty(AdminCall by, long partyId) {
        if (!parties.exists(partyId)) {
            return false;
        }
        transactions.run(() -> audit.write(by, "PARTY_BREAK", "PARTY", partyId));
        return parties.breakUp(partyId);
    }

    /** The Guild War squads (D175). */
    public List<SquadService.SquadInfo> squads() {
        return squads.list();
    }

    /** Every member gets squad.gone with BROKEN, the guild squad.closed; a match it plays goes on. @return false without the squad */
    public boolean breakSquad(AdminCall by, long squadId) {
        if (!squads.exists(squadId)) {
            return false;
        }
        transactions.run(() -> audit.write(by, "SQUAD_BREAK", "SQUAD", squadId));
        return squads.breakUp(squadId);
    }

    /** The push notify {kind, data} (lobby.md §3). */
    @Value
    public static class Notice {
        String kind;
        Object data;
    }
}
