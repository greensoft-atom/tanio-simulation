package io.tanio.lobby.guild.application;

import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildChallenge;
import io.tanio.lobby.guild.domain.GuildChallengeRepository;
import io.tanio.lobby.guild.domain.GuildChallengeStatus;
import io.tanio.lobby.guild.domain.GuildMember;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Guild challenges (guild-battles.md §4, D165(3), D175): a leader or vice challenges another guild to a friendly match of 5 v 5 or
 * 10 v 10, open 10 minutes, at most 5 open per guild. The other guild's leader and vices get notify GUILD_CHALLENGE; one of them
 * accepts with a ready squad over the lobby socket (squad.accept), declines, or lets it run out. Friendly: only match history.
 */
@Service
@RequiredArgsConstructor
public class GuildChallenges {

    static final String NOTICE = "GUILD_CHALLENGE";
    static final String DECLINED_NOTICE = "GUILD_CHALLENGE_DECLINED";

    private final Guilds guilds;
    private final GuildChallengeRepository challenges;
    private final Transactions transactions;

    public ChallengeInfo create(long me, long toGuildId, int playersPerSide) {
        if (playersPerSide != GuildWarSettings.RANKED_SIZE && playersPerSide != GuildWarSettings.MAX_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "playersPerSide: 5 or 10");
        }
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            long from = mine.getGuild().getId();
            Instant now = guilds.now();
            Guild to = guilds.guilds.findById(toGuildId).filter(Guild::isActive).orElseThrow(Guilds::guildNotFound);
            if (to.getId() == from) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_SELF", "A guild can't challenge itself");
            }
            if (challenges.isOpen(from, to.getId(), now)) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_OPEN", "There's an open challenge to this guild already");
            }
            if (challenges.openFrom(from, now) >= GuildWarSettings.MAX_OPEN_CHALLENGES) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_LIMIT", "A guild has at most "
                        + GuildWarSettings.MAX_OPEN_CHALLENGES + " open challenges");
            }
            if (challenges.countByFromGuildIdAndCreatedAtAfter(from, now.minus(Duration.ofHours(1)))
                    >= GuildWarSettings.MAX_CHALLENGES_PER_HOUR) { // each one notifies the other guild's leaders
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_LIMIT", "A guild sends at most "
                        + GuildWarSettings.MAX_CHALLENGES_PER_HOUR + " challenges an hour");
            }
            GuildChallenge c = challenges.saveAndFlush(GuildChallenge.open(from, to.getId(), playersPerSide, me, now,
                    now.plus(GuildWarSettings.CHALLENGE_LIFETIME)));
            ChallengeInfo info = ChallengeInfo.of(c, GuildBadge.of(mine.getGuild()), GuildBadge.of(to));
            guilds.notify(leadersOf(to.getId()), NOTICE, info);
            return info;
        });
    }

    /** The open challenges that my guild sent or got, oldest first. Every member sees them. */
    public List<ChallengeInfo> mine(long me) {
        return transactions.run(() -> {
            long guildId = guilds.members.guildIdOf(me).orElseThrow(Guilds::none);
            return infos(challenges.openOf(guildId, guilds.now()));
        });
    }

    /** The challenged guild says no: DECLINED; who challenged gets notify GUILD_CHALLENGE_DECLINED. */
    public ChallengeInfo decline(long me, long challengeId) {
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            GuildChallenge c = openOne(challengeId);
            if (c.getToGuildId() != mine.getGuild().getId()) {
                throw gone();
            }
            c.ended(GuildChallengeStatus.DECLINED);
            ChallengeInfo info = infos(Collections.singletonList(c)).get(0);
            guilds.notify(c.getCreatedBy(), DECLINED_NOTICE, info);
            return info;
        });
    }

    /** Who challenged takes it back: CANCELLED. */
    public ChallengeInfo cancel(long me, long challengeId) {
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeads(mine.getMember());
            GuildChallenge c = openOne(challengeId);
            if (c.getFromGuildId() != mine.getGuild().getId()) {
                throw gone();
            }
            c.ended(GuildChallengeStatus.CANCELLED);
            return infos(Collections.singletonList(c)).get(0);
        });
    }

    /** For squad.accept: an open challenge to this guild, read without a lock (GuildMatches.create checks it again, locked). */
    public ChallengeInfo openTo(long challengeId, long guildId) {
        return transactions.run(() -> {
            GuildChallenge c = challenges.findById(challengeId).filter(x -> x.isOpen(guilds.now()) && x.getToGuildId() == guildId)
                    .orElseThrow(GuildChallenges::gone);
            return infos(Collections.singletonList(c)).get(0);
        });
    }

    /** For the admin: the 50 newest challenges that the guild sent or got. */
    public List<ChallengeInfo> ofGuild(long guildId) {
        return transactions.run(() -> infos(challenges.ofGuild(guildId, PageRequest.of(0, 50))));
    }

    private GuildChallenge openOne(long challengeId) {
        GuildChallenge c = challenges.lockById(challengeId).orElseThrow(GuildChallenges::gone);
        if (!c.isOpen(guilds.now())) {
            throw gone();
        }
        return c;
    }

    private List<Long> leadersOf(long guildId) {
        return guilds.members.findByGuildIdOrderByJoinedAtAscAccountIdAsc(guildId).stream().filter(m -> m.getRole().leads())
                .map(GuildMember::getAccountId).collect(Collectors.toList());
    }

    private List<ChallengeInfo> infos(Collection<GuildChallenge> list) {
        Set<Long> ids = new HashSet<>();
        for (GuildChallenge c : list) {
            ids.add(c.getFromGuildId());
            ids.add(c.getToGuildId());
        }
        Map<Long, Guild> found = guilds.guilds.findAllById(ids).stream().collect(Collectors.toMap(Guild::getId, Function.identity()));
        List<ChallengeInfo> result = new ArrayList<>();
        for (GuildChallenge c : list) {
            result.add(ChallengeInfo.of(c, badge(found, c.getFromGuildId()), badge(found, c.getToGuildId())));
        }
        return result;
    }

    static GuildBadge badge(Map<Long, Guild> found, long guildId) {
        Guild g = found.get(guildId);
        return g == null ? GuildBadge.unknown(guildId) : GuildBadge.of(g);
    }

    static ApiException gone() {
        return new ApiException(HttpStatus.CONFLICT, "GUILD_CHALLENGE_GONE", "The challenge isn't open any more");
    }
}
