package io.tanio.lobby.guild.application;

import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildInvite;
import io.tanio.lobby.guild.domain.GuildJoinRequest;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.GuildRole;
import io.tanio.lobby.guild.domain.JoinPolicy;
import io.tanio.lobby.social.application.CardInfo;
import io.tanio.lobby.social.application.FriendService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Getting into a guild (guild.md §1): the join policy and the lowest level, requests and invites (open 7 days), the member cap and
 * the 24 h wait. A player who joins loses its other requests and invites. Every change locks the guild first (database.md §5).
 */
@Service
@RequiredArgsConstructor
public class GuildJoins {

    /** Open invites of one guild at most, so a leader can't flood players. */
    static final int MAX_OPEN_INVITES = 50;

    private final Guilds guilds;
    private final FriendService friends;
    private final Transactions transactions;

    /** OPEN: a member at once; REQUEST: a request (or the same one again); CLOSED: only by an invite. An invite of it: joined. */
    public JoinAnswer join(long me, long guildId) {
        return once(true, () -> {
            Guild guild = guilds.lockActive(guildId);
            guilds.checkFree(me, true);
            Instant now = guilds.now();
            GuildInvite invite = guilds.invites.findByGuildIdAndAccountId(guildId, me).filter(i -> i.isOpen(now)).orElse(null);
            if (invite != null) {
                return joined(guild, me);
            }
            CardInfo card = guilds.cardOf(me);
            if (card == null || card.getLevel() < guild.getMinLevelToJoin()) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_LEVEL_TOO_LOW", "This guild takes players from level " + guild.getMinLevelToJoin());
            }
            if (guild.getJoinPolicy() == JoinPolicy.CLOSED) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CLOSED", "This guild takes players only by invitation");
            }
            if (guild.getJoinPolicy() == JoinPolicy.OPEN) {
                return joined(guild, me);
            }
            GuildJoinRequest request = guilds.requests.findByGuildIdAndAccountId(guildId, me).orElse(null);
            if (request != null && request.isOpen(now)) {
                return new JoinAnswer(false, request.getId(), guilds.card(guild)); // asked twice: the same request
            }
            if (guilds.requests.countByAccountIdAndExpiresAtAfter(me, now) >= GuildSettings.MAX_OPEN_REQUESTS) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_REQUEST_LIMIT", GuildSettings.MAX_OPEN_REQUESTS + " requests are open already");
            }
            Instant expires = now.plus(GuildSettings.REQUEST_LIFETIME);
            boolean notice = true;
            if (request == null) {
                request = guilds.requests.save(GuildJoinRequest.of(guildId, me, now, expires));
            } else {
                notice = request.renew(now, expires, GuildSettings.NOTICE_QUIET);
            }
            if (notice) {
                guilds.notify(leaders(guild, me), "GUILD_REQUEST", new RequestNotice(request.getId(), guildId, card));
            }
            return new JoinAnswer(false, request.getId(), guilds.card(guild));
        });
    }

    /** The player takes its request back. Only the guild id is read before the lock (Guilds.lockMine says why). */
    public void cancelRequest(long me, long requestId) {
        transactions.run(() -> {
            long guildId = guilds.requests.guildIdOf(requestId, me).orElseThrow(GuildJoins::requestNotFound);
            guilds.guilds.lockById(guildId);
            guilds.requests.findById(requestId).ifPresent(r -> r.close(guilds.now()));
        });
    }

    /** The leader or a vice lets the player in; it gets notify GUILD_ACCEPTED. */
    public void accept(long me, long requestId) {
        once(false, () -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            GuildJoinRequest request = openRequest(mine.getGuild(), requestId);
            guilds.checkFree(request.getAccountId(), false); // a player who joins a guild loses its requests, so this is rare
            guilds.addMember(mine.getGuild(), request.getAccountId(), GuildRole.MEMBER);
            guilds.notify(request.getAccountId(), "GUILD_ACCEPTED", accepted(mine.getGuild()));
            return null;
        });
    }

    /** The leader or a vice says no; the player isn't told (the request is gone from its list). */
    public void reject(long me, long requestId) {
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            openRequest(mine.getGuild(), requestId).close(guilds.now());
        });
    }

    /**
     * The leader or a vice invites a player who isn't in a guild; it gets notify GUILD_INVITE. Between players with a block nothing
     * happens, and the answer is the same (D139).
     */
    public void invite(long me, long accountId) {
        if (me == accountId) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "You can't invite yourself");
        }
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            Guild guild = mine.getGuild();
            CardInfo card = guilds.cardOf(accountId);
            if (card == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "PLAYER_NOT_FOUND", "There's no such player");
            }
            if (guilds.members.existsById(accountId)) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_PLAYER_IN_GUILD", "This player is in a guild already");
            }
            if (friends.blockedEitherWay(me, accountId)) {
                return;
            }
            Instant now = guilds.now();
            Instant expires = now.plus(GuildSettings.REQUEST_LIFETIME);
            GuildInvite invite = guilds.invites.findByGuildIdAndAccountId(guild.getId(), accountId).orElse(null);
            if ((invite == null || !invite.isOpen(now))
                    && guilds.invites.findByGuildIdAndExpiresAtAfterOrderById(guild.getId(), now).size() >= MAX_OPEN_INVITES) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_INVITE_LIMIT", MAX_OPEN_INVITES + " invites are open already");
            }
            boolean notice = true;
            if (invite == null) {
                invite = guilds.invites.save(GuildInvite.of(guild.getId(), accountId, me, now, expires));
            } else {
                notice = invite.renew(me, now, expires, GuildSettings.NOTICE_QUIET);
            }
            if (notice) {
                guilds.notify(accountId, "GUILD_INVITE", new InviteNotice(invite.getId(), guilds.card(guild), guilds.cardOf(me)));
            }
        });
    }

    /** The leader or a vice takes an invite back. */
    public void cancelInvite(long me, long inviteId) {
        transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            guilds.invites.findById(inviteId).filter(i -> i.getGuildId() == mine.getGuild().getId()).ifPresent(i -> i.close(guilds.now()));
        });
    }

    /**
     * The invited player joins; the level and the join policy don't matter (the leader or a vice chose it). The invite is read with
     * a lock after the guild's lock, so a cancel that was just committed is seen.
     */
    public GuildCard acceptInvite(long me, long inviteId) {
        return once(true, () -> {
            long guildId = guilds.invites.guildIdOf(inviteId, me).orElseThrow(GuildJoins::inviteNotFound);
            Guild guild = guilds.guilds.lockById(guildId).filter(Guild::isActive).orElseThrow(GuildJoins::inviteNotFound);
            Instant now = guilds.now();
            guilds.invites.lockById(inviteId).filter(i -> i.getAccountId() == me && i.isOpen(now)).orElseThrow(GuildJoins::inviteNotFound);
            guilds.checkFree(me, true);
            return joined(guild, me).getGuild();
        });
    }

    public void declineInvite(long me, long inviteId) {
        transactions.run(() -> {
            long guildId = guilds.invites.guildIdOf(inviteId, me).orElseThrow(GuildJoins::inviteNotFound);
            guilds.guilds.lockById(guildId);
            guilds.invites.findById(inviteId).ifPresent(i -> i.close(guilds.now()));
        });
    }

    /** My open invites and requests, newest first; those of guilds that are gone are left out. */
    public MyInvites mine(long me) {
        Instant now = guilds.now();
        List<MyInvites.Invite> invites = new ArrayList<>();
        for (GuildInvite i : guilds.invites.findByAccountIdAndExpiresAtAfterOrderByIdDesc(me, now)) {
            guilds.guilds.findById(i.getGuildId()).filter(Guild::isActive).ifPresent(g -> invites.add(
                    new MyInvites.Invite(i.getId(), guilds.card(g), guilds.cardOf(i.getInvitedBy()), i.getCreatedAt(), i.getExpiresAt())));
        }
        List<MyInvites.Request> requests = new ArrayList<>();
        for (GuildJoinRequest r : guilds.requests.findByAccountIdAndExpiresAtAfterOrderByIdDesc(me, now)) {
            guilds.guilds.findById(r.getGuildId()).filter(Guild::isActive).ifPresent(g -> requests.add(
                    new MyInvites.Request(r.getId(), guilds.card(g), r.getCreatedAt(), r.getExpiresAt())));
        }
        return new MyInvites(invites, requests);
    }

    /**
     * A transaction that adds a member. Two guilds that take the same player at the same moment: the primary key of guild_member
     * lets only one of them commit, the other one gets this answer.
     */
    private <T> T once(boolean me, Supplier<T> work) {
        try {
            return transactions.run(work);
        } catch (DataIntegrityViolationException e) {
            throw me ? new ApiException(HttpStatus.CONFLICT, "GUILD_ALREADY_MEMBER", "You are in a guild already")
                    : new ApiException(HttpStatus.CONFLICT, "GUILD_PLAYER_IN_GUILD", "This player is in a guild already");
        }
    }

    private JoinAnswer joined(Guild guild, long me) {
        guilds.addMember(guild, me, GuildRole.MEMBER);
        return new JoinAnswer(true, null, guilds.card(guild));
    }

    /** With a lock after the guild's lock: a request deleted at this moment (an account deleted) waits and is gone then. */
    private GuildJoinRequest openRequest(Guild guild, long requestId) {
        Instant now = guilds.now();
        return guilds.requests.lockById(requestId).filter(r -> r.getGuildId() == guild.getId() && r.isOpen(now))
                .orElseThrow(GuildJoins::requestNotFound);
    }

    /** Leader and vices, without those who have a block with the player either way. */
    private List<Long> leaders(Guild guild, long player) {
        return guilds.membersOf(guild.getId()).stream().filter(m -> m.getRole().leads()).map(GuildMember::getAccountId)
                .filter(id -> !friends.blockedEitherWay(id, player)).collect(Collectors.toList());
    }

    private static Object accepted(Guild guild) {
        return Collections.singletonMap("guildId", guild.getId());
    }

    private static ApiException requestNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "GUILD_REQUEST_NOT_FOUND", "This request isn't open (any more)");
    }

    private static ApiException inviteNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "GUILD_INVITE_NOT_FOUND", "This invite isn't open (any more)");
    }

    /** notify GUILD_REQUEST to the leader and the vices. */
    @Value
    static class RequestNotice {
        long requestId;
        long guildId;
        CardInfo card;
    }

    /** notify GUILD_INVITE to the invited player. */
    @Value
    static class InviteNotice {
        long inviteId;
        GuildCard guild;
        /** Null while that card isn't visible. */
        CardInfo invitedBy;
    }
}
