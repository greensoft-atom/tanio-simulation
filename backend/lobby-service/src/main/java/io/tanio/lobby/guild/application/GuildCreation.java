package io.tanio.lobby.guild.application;

import io.tanio.common.data.JobRunner;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.GuildRole;
import io.tanio.lobby.guild.domain.GuildStatus;
import io.tanio.lobby.guild.domain.JoinPolicy;
import io.tanio.lobby.social.application.CardInfo;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * A new guild in the three steps of database.md §5, so the gems are never lost or taken twice (D154):
 * <ol>
 * <li>lobby: the guild in CREATING and the leader's member row. Name and tag are reserved, and the player can't join another guild.
 * <li>player-service: the blocked words, then the fee; the guild id is the reference of the wallet row, so a repeat pays nothing.
 * <li>lobby: ACTIVE; or, if player-service refused, the rows are deleted.
 * </ol>
 * Without an answer in step 2 the guild stays CREATING: a repeated create of the player, or the job guild-fees after 2 minutes, asks
 * again. No HTTP call is made inside a transaction.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuildCreation {

    static final Duration RETRY_AFTER = Duration.ofMinutes(2);

    private final Guilds guilds;
    private final GuildService service;
    private final GuildSettings settings;
    private final GuildFees fees;
    private final JobRunner jobs;
    private final Transactions transactions;
    /** Guilds whose fee is being settled now. */
    private final Set<Long> settling = ConcurrentHashMap.newKeySet();

    /** @return my guild, ACTIVE, or CREATING if player-service didn't answer (it becomes ACTIVE or goes within minutes) */
    public MyGuild create(long me, String name, String tag, JoinPolicy policyOrNull) {
        GuildNames.check(name, tag);
        JoinPolicy policy = policyOrNull == null ? JoinPolicy.REQUEST : policyOrNull;
        Guild guild = transactions.run(() -> ownCreating(me));
        if (guild == null) {
            CardInfo card = guilds.cardOf(me);
            if (card == null || card.getLevel() < settings.createLevel()) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_LEVEL_TOO_LOW", "A guild can be created from level " + settings.createLevel());
            }
            guild = reserve(me, name, tag, policy);
        }
        ApiException refusal = settle(guild);
        if (refusal != null) {
            throw refusal;
        }
        return service.mine(me);
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    void run() {
        jobs.run("guild-fees", Duration.ofMinutes(5), this::finishOpen);
    }

    /** The job guild-fees: guilds still CREATING after 2 minutes ask player-service again (a crash or a lost answer). */
    public String finishOpen() {
        List<Guild> open = guilds.guilds.findByStatusAndCreatedAtBeforeOrderById(GuildStatus.CREATING, guilds.now().minus(RETRY_AFTER));
        int done = 0;
        for (Guild guild : open) {
            settle(guild);
            if (!transactions.run(() -> guilds.guilds.findById(guild.getId()).filter(Guild::isCreating).isPresent())) {
                done++;
            }
        }
        return done + " of " + open.size() + " guilds settled";
    }

    /** Step 1, with the checks a player sees. */
    private Guild reserve(long me, String name, String tag, JoinPolicy policy) {
        try {
            return transactions.run(() -> {
                guilds.checkFree(me, true);
                if (guilds.guilds.existsByName(name)) {
                    throw nameTaken();
                }
                if (guilds.guilds.existsByTag(tag)) {
                    throw tagTaken();
                }
                Guild guild = guilds.guilds.saveAndFlush(Guild.creating(name, tag, policy, me, guilds.now()));
                guilds.members.saveAndFlush(GuildMember.of(me, guild.getId(), GuildRole.LEADER, guilds.now()));
                return guild;
            });
        } catch (DataIntegrityViolationException e) { // another player at the same moment, or a second request of mine
            if (guilds.members.existsById(me)) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_ALREADY_MEMBER", "You are in a guild already");
            }
            throw guilds.guilds.existsByTag(tag) && !guilds.guilds.existsByName(name) ? tagTaken() : nameTaken();
        }
    }

    /**
     * Steps 2 and 3, for one guild at a time: the player's repeated create and the job never ask at the same moment, so a refusal
     * can't delete a guild whose fee another call is taking just now. player-service answers "paid" for good once the fee is taken.
     * The lobby runs as one instance (services.md §4), so a set in memory is enough.
     *
     * @return the refusal of player-service, or null (paid, no answer yet, or another call settles it now)
     */
    private ApiException settle(Guild guild) {
        if (!settling.add(guild.getId())) {
            return null; // stays CREATING for this caller
        }
        try {
            GuildFees.FeeAnswer answer = fees.pay(guild.getLeaderId(), guild.getId(), settings.createBlue(), guild.getName(), guild.getTag());
            if (answer.getResult() == GuildFees.FeeAnswer.Result.UNKNOWN) {
                log.warn("Guild {}: no answer about the fee of account {}; it stays CREATING and is asked again", guild.getId(),
                        guild.getLeaderId());
                return null;
            }
            boolean deleted = transactions.run(() -> {
                Guild locked = guilds.guilds.lockById(guild.getId()).filter(Guild::isCreating).orElse(null);
                if (locked == null) {
                    return false; // an admin removed it meanwhile
                }
                guilds.updated(locked, locked.getLeaderId()); // the creator's client loads its guild again
                if (answer.getResult() == GuildFees.FeeAnswer.Result.PAID) {
                    locked.activate();
                    guilds.cardEvents.guildChanged(locked); // shown from now on (D173)
                    guilds.cardEvents.membershipChanged(Collections.singletonList(locked.getLeaderId()), locked.getId());
                    return false;
                }
                guilds.members.findById(locked.getLeaderId()).filter(m -> m.getGuildId() == locked.getId()).ifPresent(guilds.members::delete);
                guilds.guilds.delete(locked);
                return true;
            });
            if (!deleted) {
                return null;
            }
            log.info("Guild {} '{}' of account {} not created: {}", guild.getId(), guild.getName(), guild.getLeaderId(), answer.getCode());
            return new ApiException(answer.getStatus(), answer.getCode(), answer.getMessage());
        } finally {
            settling.remove(guild.getId());
        }
    }

    /** A guild of mine that is still CREATING: a repeated request continues it. */
    private Guild ownCreating(long me) {
        return guilds.members.findById(me).filter(m -> m.getRole() == GuildRole.LEADER)
                .flatMap(m -> guilds.guilds.findById(m.getGuildId())).filter(Guild::isCreating).orElse(null);
    }

    static ApiException nameTaken() {
        return new ApiException(HttpStatus.CONFLICT, "GUILD_NAME_TAKEN", "This guild name is taken");
    }

    static ApiException tagTaken() {
        return new ApiException(HttpStatus.CONFLICT, "GUILD_TAG_TAKEN", "This guild tag is taken");
    }
}
