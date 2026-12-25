package io.tanio.lobby.live.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.lobby.guild.application.GuildDirectory;
import io.tanio.lobby.guild.application.GuildSettings;
import io.tanio.lobby.social.application.CatalogService;
import io.tanio.lobby.social.application.FriendService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;

/**
 * Quick chat and emotes in the lobby (lobby.md §9, D140): only ids of the catalog, nothing stored, only receivers with a socket
 * get them. Channels: friend:&lt;accountId&gt;, party and guild (step 3e). A block ends the friendship, and a party never holds two
 * players with a block between them (PartyBook); in the guild channel the players with a block either way are left out. So nothing
 * reaches a blocked player. The leader and the vices also send broadcasts to the guild (guild.md §4), one per guild in 10 s.
 */
@Service
@RequiredArgsConstructor
public class ChatService {

    /** Quick chats and emotes together, per account. */
    static final int MAX_MESSAGES = 5;
    static final Duration WINDOW = Duration.ofSeconds(5);
    private static final String FRIEND = "friend:";

    private final Sockets sockets;
    private final PresenceBook presence;
    private final PartyBook parties;
    private final CatalogService catalog;
    private final GuildDirectory guilds;
    private final FriendService friends;
    private final Clock clock;
    /** Account → the times of its last quick chats and emotes; a new socket of the account doesn't start again. */
    private final Map<Long, Deque<Instant>> recent = new HashMap<>();
    /** Guild → the time of its last broadcast. */
    private final Map<Long, Instant> broadcasts = new HashMap<>();

    /** chat.quick {to, phraseId} or emote.send {to, emoteId}. */
    void handle(LiveSocket socket, Long rid, String type, JsonNode data) {
        boolean phrase = type.equals("chat.quick");
        String idField = phrase ? "phraseId" : "emoteId";
        JsonNode idNode = data.path(idField);
        int id = idNode.canConvertToInt() ? idNode.asInt() : 0;
        if (phrase ? !catalog.hasPhrase(id) : !catalog.hasEmote(id)) {
            sockets.error(socket, rid, "VALIDATION_FAILED", idField + ": not in the catalog (GET /social/catalog)");
            return;
        }
        long me = socket.getAccountId();
        if (!count(me, clock.instant())) { // first: the receivers may need the blocks from MySQL
            sockets.error(socket, rid, "CHAT_TOO_OFTEN", MAX_MESSAGES + " quick chats and emotes in " + WINDOW.getSeconds() + " s");
            return;
        }
        String to = data.path("to").asText("");
        Receivers receivers = receivers(me, to);
        if (receivers == null) {
            sockets.error(socket, rid, "VALIDATION_FAILED", "to: friend:<accountId> of a friend, or party or guild when you are in one");
            return;
        }
        Object message = phrase ? new Phrase(me, receivers.channel, id) : new Emote(me, receivers.channel, id);
        sockets.push(receivers.accounts, phrase ? "chat.quick" : "emote", message);
        sockets.ok(socket, rid, null);
    }

    /**
     * guild.broadcast {phraseId} or {emoteId} of the leader or a vice: guild.broadcast {from, phraseId, emoteId} to the online members,
     * without those with a block either way. It counts as a quick chat too.
     */
    void broadcast(LiveSocket socket, Long rid, JsonNode data) {
        JsonNode phraseNode = data.path("phraseId");
        JsonNode emoteNode = data.path("emoteId");
        Integer phraseId = phraseNode.canConvertToInt() ? phraseNode.asInt() : null;
        Integer emoteId = emoteNode.canConvertToInt() ? emoteNode.asInt() : null;
        if ((phraseId == null) == (emoteId == null) || phraseId != null && !catalog.hasPhrase(phraseId)
                || emoteId != null && !catalog.hasEmote(emoteId)) {
            sockets.error(socket, rid, "VALIDATION_FAILED", "phraseId or emoteId of the catalog (GET /social/catalog)");
            return;
        }
        long me = socket.getAccountId();
        GuildDirectory.Membership guild = guilds.of(me);
        if (guild == null || !guild.getRole().leads()) {
            sockets.error(socket, rid, "GUILD_NOT_ALLOWED", "Only the leader and the vices of a guild can broadcast");
            return;
        }
        Instant now = clock.instant();
        String tooOften = countBroadcast(guild.getGuildId(), me, now);
        if (tooOften != null) {
            sockets.error(socket, rid, "CHAT_TOO_OFTEN", tooOften);
            return;
        }
        sockets.push(guildMates(me), "guild.broadcast", new Broadcast(me, phraseId, emoteId));
        sockets.ok(socket, rid, null);
    }

    /** Every second: forgets the accounts without a message in the last 5 s, and old broadcasts. */
    synchronized void tick(Instant now) {
        broadcasts.values().removeIf(at -> !now.isBefore(at.plus(GuildSettings.BROADCAST_EVERY)));
        Iterator<Deque<Instant>> all = recent.values().iterator();
        while (all.hasNext()) {
            Deque<Instant> times = all.next();
            forgetOld(times, now);
            if (times.isEmpty()) {
                all.remove();
            }
        }
    }

    /**
     * One broadcast per guild in 10 s, and it counts as a message of the sender. Both limits are checked before either counts, so
     * a refused broadcast takes nobody's turn.
     *
     * @return why it's refused, or null
     */
    private synchronized String countBroadcast(long guildId, long accountId, Instant at) {
        Instant last = broadcasts.get(guildId);
        if (last != null && at.isBefore(last.plus(GuildSettings.BROADCAST_EVERY))) {
            return "One broadcast per guild in " + GuildSettings.BROADCAST_EVERY.getSeconds() + " s";
        }
        if (!count(accountId, at)) {
            return MAX_MESSAGES + " quick chats and emotes in " + WINDOW.getSeconds() + " s";
        }
        broadcasts.put(guildId, at);
        return null;
    }

    /** The other members of my guild, without those with a block either way (lobby.md §9). */
    private List<Long> guildMates(long me) {
        List<Long> mates = new ArrayList<>(guilds.mates(me));
        if (!mates.isEmpty()) {
            Set<Long> blocked = friends.blockedEitherWay(me);
            mates.removeIf(blocked::contains);
        }
        return mates;
    }

    /** @return false if this would be the 6th message within 5 s; then it doesn't count */
    private synchronized boolean count(long accountId, Instant at) {
        Deque<Instant> times = recent.computeIfAbsent(accountId, k -> new ArrayDeque<>(MAX_MESSAGES));
        forgetOld(times, at);
        if (times.size() >= MAX_MESSAGES) {
            return false;
        }
        times.addLast(at);
        return true;
    }

    private static void forgetOld(Deque<Instant> times, Instant now) {
        while (!times.isEmpty() && !now.isBefore(times.peekFirst().plus(WINDOW))) {
            times.removeFirst();
        }
    }

    /** For tests: accounts with a message in the window. */
    synchronized int size() {
        return recent.size();
    }

    /** @return null if the channel is wrong, or the friend isn't one */
    private Receivers receivers(long me, String to) {
        if (to.equals("party")) {
            PartyBook.Snapshot party = parties.of(me);
            if (party == null) {
                return null;
            }
            List<Long> others = new ArrayList<>(party.getMembers());
            others.remove(Long.valueOf(me));
            return new Receivers("party", others);
        }
        if (to.equals("guild")) {
            return guilds.of(me) == null ? null : new Receivers("guild", guildMates(me));
        }
        if (to.startsWith(FRIEND)) {
            try {
                long friend = Long.parseLong(to.substring(FRIEND.length()));
                return presence.isFriend(me, friend) ? new Receivers("friend", Collections.singletonList(friend)) : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    @Value
    private static class Receivers {
        String channel;
        List<Long> accounts;
    }

    /** chat.quick {from, channel, phraseId}: channel friend, party or guild. */
    @Value
    static class Phrase {
        long from;
        String channel;
        int phraseId;
    }

    /** emote {from, channel, emoteId}. */
    @Value
    static class Emote {
        long from;
        String channel;
        int emoteId;
    }

    /** guild.broadcast {from, phraseId, emoteId}: one of the two is null. */
    @Value
    static class Broadcast {
        long from;
        Integer phraseId;
        Integer emoteId;
    }
}
