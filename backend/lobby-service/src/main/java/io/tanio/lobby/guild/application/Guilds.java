package io.tanio.lobby.guild.application;

import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildCooldown;
import io.tanio.lobby.guild.domain.GuildCooldownRepository;
import io.tanio.lobby.guild.domain.GuildInviteRepository;
import io.tanio.lobby.guild.domain.GuildJoinRequestRepository;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.GuildMemberRepository;
import io.tanio.lobby.guild.domain.GuildRepository;
import io.tanio.lobby.guild.domain.GuildRole;
import io.tanio.lobby.social.application.CardInfo;
import io.tanio.lobby.social.application.CardService;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * The steps that the guild services share (database.md §5): lock the guild first, then read and change its members. Every method
 * runs inside the caller's transaction. A change publishes {@link GuildNews}; nothing is pushed before the commit.
 */
@Component
@RequiredArgsConstructor
class Guilds {

    final GuildRepository guilds;
    final GuildMemberRepository members;
    final GuildJoinRequestRepository requests;
    final GuildInviteRepository invites;
    final GuildCooldownRepository cooldowns;
    final GuildLevels levels;
    final CardService cards;
    final GuildCardEvents cardEvents;
    private final ApplicationEventPublisher news;
    private final Clock clock;

    Instant now() {
        return clock.instant();
    }

    /** Locks an active guild. */
    Guild lockActive(long guildId) {
        return guilds.lockById(guildId).filter(Guild::isActive).orElseThrow(Guilds::guildNotFound);
    }

    /**
     * Locks the guild of the player, then reads its membership: a kick, a new role or a transfer that was committed while this
     * transaction waited for the lock is seen. It must be the first read of the transaction: only the guild id is read before the
     * lock, because Hibernate would give an entity read before the lock again without the changes of the others.
     *
     * @throws ApiException GUILD_NONE, or GUILD_CREATING while the fee of a new guild isn't settled
     */
    Mine lockMine(long accountId) {
        long guildId = members.guildIdOf(accountId).orElseThrow(Guilds::none);
        Guild guild = guilds.lockById(guildId).orElseThrow(Guilds::none);
        GuildMember member = members.findById(accountId).filter(m -> m.getGuildId() == guild.getId()).orElseThrow(Guilds::none);
        if (guild.isCreating()) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_CREATING", "The guild is being created. Try again in a minute");
        }
        if (!guild.isActive()) {
            throw none();
        }
        return new Mine(guild, member);
    }

    /** A guild that checked in to a tournament plays nothing else until it is out (D186). */
    static void checkNotInTournament(Guild guild, Instant now) {
        Long contestId = guild.tournamentAt(now);
        if (contestId != null) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_IN_TOURNAMENT", "The guild " + guild.getName() + " plays in tournament "
                    + contestId + ": no queue and no challenges until it is out");
        }
    }

    /** Leader and vices may do it. */
    static void checkLeads(GuildMember me) {
        if (!me.getRole().leads()) {
            throw notAllowed("Only the leader and the vices can do this");
        }
    }

    static void checkLeader(GuildMember me) {
        if (me.getRole() != GuildRole.LEADER) {
            throw notAllowed("Only the leader can do this");
        }
    }

    /** Not in a guild, and not waiting after leaving one (guild.md §1). */
    void checkFree(long accountId, boolean me) {
        if (members.existsById(accountId)) {
            throw me ? new ApiException(HttpStatus.CONFLICT, "GUILD_ALREADY_MEMBER", "You are in a guild already")
                    : new ApiException(HttpStatus.CONFLICT, "GUILD_PLAYER_IN_GUILD", "This player is in a guild already");
        }
        Instant until = cooldowns.findById(accountId).map(GuildCooldown::getUntilAt).filter(now()::isBefore).orElse(null);
        if (until != null) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_COOLDOWN", (me ? "You" : "This player")
                    + " left a guild less than 24 hours ago. Joining is possible from " + until);
        }
    }

    /** A new member: the cap of the level, then the row; the player's other requests and invites are gone (guild.md §1). */
    void addMember(Guild guild, long accountId, GuildRole role) {
        if (!cards.visible(accountId).isPresent()) { // banned or deleted meanwhile
            throw new ApiException(HttpStatus.NOT_FOUND, "PLAYER_NOT_FOUND", "There's no such player");
        }
        if (guild.getMemberCount() >= levels.memberCap(guild.getLevel())) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_FULL", "The guild is full");
        }
        members.saveAndFlush(GuildMember.of(accountId, guild.getId(), role, now())); // the primary key: one guild per player
        guild.memberJoined();
        requests.deleteOf(accountId);
        invites.deleteOf(accountId);
        cardEvents.membershipChanged(Collections.singletonList(accountId), guild.getId());
        updated(guild, accountId);
    }

    /** @param cooldown leave and kick: 24 h before another guild; not after disbanding or a deleted account */
    void removeMember(Guild guild, GuildMember member, boolean cooldown) {
        members.delete(member);
        guild.memberLeft();
        if (cooldown) {
            Instant until = now().plus(GuildSettings.COOLDOWN);
            GuildCooldown row = cooldowns.findById(member.getAccountId()).orElse(null);
            if (row == null) {
                cooldowns.save(GuildCooldown.of(member.getAccountId(), until));
            } else {
                row.extend(until);
            }
        }
        cardEvents.membershipChanged(Collections.singletonList(member.getAccountId()), null);
        updated(guild, member.getAccountId());
    }

    /** The members of a guild, the longest-serving first. */
    List<GuildMember> membersOf(long guildId) {
        return members.findByGuildIdOrderByJoinedAtAscAccountIdAsc(guildId);
    }

    GuildMember memberOf(Guild guild, long accountId) {
        return members.findById(accountId).filter(m -> m.getGuildId() == guild.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "GUILD_MEMBER_NOT_FOUND", "This player isn't in your guild"));
    }

    GuildCard card(Guild guild) {
        return GuildCard.of(guild, levels.memberCap(guild.getLevel()), cards.visible(guild.getLeaderId()).orElse(null));
    }

    CardInfo cardOf(long accountId) {
        return cards.visible(accountId).orElse(null);
    }

    void updated(Guild guild, Long... accounts) {
        news.publishEvent(new GuildNews.Updated(guild.getId(), Arrays.asList(accounts)));
    }

    void notify(List<Long> to, String kind, Object data) {
        if (!to.isEmpty()) {
            news.publishEvent(new GuildNews.Notify(to, kind, data));
        }
    }

    /** After the commit the squads of these guilds may form again (D175). */
    void matchEnded(long guildMatchId, List<Long> guildIds) {
        news.publishEvent(new GuildNews.MatchEnded(guildMatchId, guildIds));
    }

    void notify(long to, String kind, Object data) {
        notify(Collections.singletonList(to), kind, data);
    }

    static ApiException guildNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "GUILD_NOT_FOUND", "There's no such guild");
    }

    static ApiException none() {
        return new ApiException(HttpStatus.NOT_FOUND, "GUILD_NONE", "You aren't in a guild");
    }

    static ApiException notAllowed(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "GUILD_NOT_ALLOWED", message);
    }

    /** My locked guild and my row. */
    @Value
    static class Mine {
        Guild guild;
        GuildMember member;
    }
}
