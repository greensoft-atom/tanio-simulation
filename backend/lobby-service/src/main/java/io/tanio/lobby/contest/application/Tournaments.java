package io.tanio.lobby.contest.application;

import io.tanio.common.data.Json;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.Outbox;
import io.tanio.lobby.contest.domain.Bracket;
import io.tanio.lobby.contest.domain.BracketStatus;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestBracket;
import io.tanio.lobby.contest.domain.ContestBracketRepository;
import io.tanio.lobby.contest.domain.ContestEntry;
import io.tanio.lobby.contest.domain.ContestEntryRepository;
import io.tanio.lobby.contest.domain.ContestEntryStatus;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestRoster;
import io.tanio.lobby.contest.domain.ContestRosterRepository;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.ContestType;
import io.tanio.lobby.contest.domain.TournamentRules;
import io.tanio.lobby.guild.application.GuildBadge;
import io.tanio.lobby.guild.application.GuildSettings;
import io.tanio.lobby.guild.application.GuildsForContests;
import io.tanio.lobby.live.application.SquadService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Tournaments up to the bracket (guild-battles.md §5.3, D186, step 5f part 1): a leader or vice registers the guild's roster, may
 * change it until registration closes and withdraw until 5 minutes before the start; checks in from 20 to 5 minutes before the
 * start; 5 minutes before it the checked-in guilds take the places in the order of registration, and the bracket is made, seeded by
 * rating. Every step locks the tournament's row first, so they never cross; a guild row is locked after it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Tournaments {

    /** A guild that checked in is busy at the latest until this long after the planned end. */
    static final Duration BUSY_AFTER_END = Duration.ofHours(1);
    private static final int CONTESTS = 10;

    private final ContestRepository contests;
    private final ContestEntryRepository entries;
    private final ContestRosterRepository rosters;
    private final ContestBracketRepository brackets;
    private final GuildsForContests guilds;
    private final GuildSettings guildSettings;
    private final SquadService squads;
    private final Outbox outbox;
    private final Json json;
    private final Transactions transactions;
    private final Clock clock;

    /** A guild's entry: REGISTERED (waiting while beyond maxGuilds), CHECKED_IN, then ACTIVE with its seed, or OUT. */
    @Value
    public static class EntryInfo {
        GuildBadge guild;
        ContestEntryStatus status;
        /** In the order of registration, 1 first: who takes a place first. */
        int position;
        /** Beyond maxGuilds: it takes a place only if a guild before it doesn't check in. */
        boolean waiting;
        Integer seed;
        Instant registeredAt;
        /** Only for the guild's own members and the admin: the roster, the substitutes last. */
        List<Long> roster;
    }

    /** A slot of the bracket. */
    @Value
    public static class SlotInfo {
        int round;
        int slot;
        GuildBadge guildA;
        GuildBadge guildB;
        int winsA;
        int winsB;
        Long winnerGuildId;
        Instant startsAt;
        BracketStatus status;
        Instant decidedAt;
    }

    /**
     * Registers my guild's roster, or changes it: playersPerSide to playersPerSide + 3 members of the guild for
     * guild.treasury-member-hours, none on another guild's roster. The order of registration stays.
     *
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_REGISTRATION_CLOSED, GUILD_NONE, GUILD_NOT_ALLOWED, CONTEST_GUILD_LEVEL,
     *                      VALIDATION_FAILED, CONTEST_ROSTER_TAKEN, CONTEST_FULL (as many waiting as places)
     */
    public EntryInfo register(long me, long contestId, List<Long> accountIds) {
        return transactions.run(() -> {
            GuildsForContests.Place place = leading(me, contestId);
            long guildId = place.getGuildId();
            Contest c = lock(contestId);
            Instant now = clock.instant();
            if (c.getStatus() != ContestStatus.REGISTRATION || now.isBefore(c.getRegistrationOpensAt())
                    || !now.isBefore(c.getRegistrationClosesAt())) {
                throw new ApiException(HttpStatus.CONFLICT, "CONTEST_REGISTRATION_CLOSED", "Registration is from "
                        + c.getRegistrationOpensAt() + " to " + c.getRegistrationClosesAt() + "; the tournament is " + c.getStatus());
            }
            if (place.getLevel() < c.getMinGuildLevel()) {
                throw new ApiException(HttpStatus.CONFLICT, "CONTEST_GUILD_LEVEL", "The tournament is for guilds of level "
                        + c.getMinGuildLevel() + " and up");
            }
            List<Long> roster = roster(c, guildId, accountIds, now);
            List<ContestRoster> taken = rosters.findByContestIdAndAccountIdIn(contestId, roster).stream()
                    .filter(r -> r.getGuildId() != guildId).collect(Collectors.toList());
            if (!taken.isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT, "CONTEST_ROSTER_TAKEN", "Player " + taken.get(0).getAccountId()
                        + " is on the roster of another guild in this tournament");
            }
            if (!entries.existsById(new ContestEntry.Key(contestId, guildId))) {
                if (entries.countByContestId(contestId) >= (long) TournamentRules.ENTRIES_PER_PLACE * c.getMaxGuilds()) {
                    throw new ApiException(HttpStatus.CONFLICT, "CONTEST_FULL", "The tournament has " + c.getMaxGuilds()
                            + " places and as many on its waiting list");
                }
                entries.save(ContestEntry.registered(contestId, guildId, now));
            }
            int starters = TournamentRules.read(json.tree(c.getRules())).getPlayersPerSide();
            Map<Long, ContestRoster> before = rosters.findByContestIdAndGuildIdOrderBySubstituteAscAccountIdAsc(contestId, guildId)
                    .stream().collect(Collectors.toMap(ContestRoster::getAccountId, Function.identity()));
            for (int i = 0; i < roster.size(); i++) {
                ContestRoster kept = before.remove(roster.get(i));
                if (kept == null) {
                    rosters.save(ContestRoster.of(contestId, roster.get(i), guildId, i >= starters));
                } else {
                    kept.setSubstitute(i >= starters);
                }
            }
            rosters.deleteAll(before.values());
            rosters.flush();
            return entry(c, guildId, true);
        });
    }

    /**
     * My guild leaves the tournament, until 5 minutes before the start (when the check-in closes and the places are taken): its entry
     * and roster go, and after its check-in it may queue and challenge again.
     *
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_REGISTRATION_CLOSED, GUILD_NONE, GUILD_NOT_ALLOWED, CONTEST_NOT_ENTERED
     */
    public void withdraw(long me, long contestId) {
        transactions.run(() -> {
            long guildId = leading(me, contestId).getGuildId();
            Contest c = lock(contestId);
            Instant until = c.getStartsAt().minus(TournamentRules.SEATING);
            if (c.getStatus() != ContestStatus.REGISTRATION || !clock.instant().isBefore(until)) {
                throw new ApiException(HttpStatus.CONFLICT, "CONTEST_REGISTRATION_CLOSED", "A withdrawal is until " + until
                        + "; the tournament is " + c.getStatus());
            }
            ContestEntry entry = entries.findById(new ContestEntry.Key(contestId, guildId)).orElseThrow(Tournaments::notEntered);
            rosters.deleteRoster(contestId, guildId);
            entries.delete(entry);
            guilds.leaveTournament(guildId, contestId);
        });
    }

    /**
     * My guild is present, from 20 to 5 minutes before the start; from then on until it is out it can't queue, challenge or accept a
     * challenge. Again changes nothing.
     *
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_CHECK_IN_CLOSED, GUILD_NONE, GUILD_NOT_ALLOWED, CONTEST_NOT_ENTERED,
     *                      GUILD_IN_TOURNAMENT (it checked in to another tournament that goes on)
     */
    public EntryInfo checkIn(long me, long contestId) {
        EntryInfo checkedIn = transactions.run(() -> {
            long guildId = leading(me, contestId).getGuildId();
            Contest c = lock(contestId);
            Instant now = clock.instant();
            Instant opens = c.getStartsAt().minus(TournamentRules.CHECK_IN_OPENS);
            Instant closes = c.getStartsAt().minus(TournamentRules.SEATING);
            if (c.getStatus() != ContestStatus.REGISTRATION || now.isBefore(opens) || !now.isBefore(closes)) {
                throw new ApiException(HttpStatus.CONFLICT, "CONTEST_CHECK_IN_CLOSED", "The check-in is from " + opens + " to "
                        + closes + "; the tournament is " + c.getStatus());
            }
            ContestEntry entry = entries.findById(new ContestEntry.Key(contestId, guildId)).orElseThrow(Tournaments::notEntered);
            if (!guilds.enterTournament(guildId, contestId, c.getEndsAt().plus(BUSY_AFTER_END), now)) {
                throw noGuild(); // disbanded just now
            }
            entry.checkedIn();
            return entry(c, guildId, true);
        });
        squads.unqueueGuild(checkedIn.getGuild().getGuildId()); // a squad that queued before can't stay in the queue
        return checkedIn;
    }

    /** @return the tournaments seated or cancelled now (the engine's step, 5 minutes before their start) */
    public int seatDue(Instant now) {
        int done = 0;
        for (Contest c : contests.findByTypeAndStatusAndStartsAtLessThanEqualOrderByStartsAt(ContestType.TOURNAMENT,
                ContestStatus.REGISTRATION, now.plus(TournamentRules.SEATING), PageRequest.of(0, CONTESTS))) {
            try {
                if (transactions.run(() -> seat(c.getId(), now))) {
                    done++;
                }
            } catch (RuntimeException e) {
                log.error("Contest {}: the seating failed, the next run tries again", c.getId(), e);
            }
        }
        return done;
    }

    /**
     * The checked-in guilds that are still active take the places in the order of registration (who registered within maxGuilds
     * first, then the waiting ones); the others are OUT and free again. Fewer than 4: cancelled, with its news post. Else the seeds by
     * the rating of the start's season, then the order of registration, and the bracket with all its rounds.
     */
    private boolean seat(long contestId, Instant now) {
        Contest c = contests.lockById(contestId).orElseThrow(IllegalStateException::new);
        if (c.getStatus() != ContestStatus.REGISTRATION) {
            return false;
        }
        List<ContestEntry> all = entries.findByContestIdOrderByRegisteredAtAscGuildIdAsc(contestId);
        Set<Long> active = guilds.activeOf(all.stream().map(ContestEntry::getGuildId).collect(Collectors.toList()));
        List<ContestEntry> taking = all.stream().filter(e -> e.getStatus() == ContestEntryStatus.CHECKED_IN
                && active.contains(e.getGuildId())).limit(c.getMaxGuilds()).collect(Collectors.toList());
        if (taking.size() < TournamentRules.MIN_GUILDS) {
            all.forEach(ContestEntry::out);
            c.cancelled();
            guilds.endTournament(contestId);
            outbox.publish(-contestId, ContestNews.tooFew(c, name(c), taking.size(), now), ContestEngine.PLAYER);
            log.info("Contest {} (tournament): cancelled, {} guilds checked in", contestId, taking.size());
            return true;
        }
        List<Long> freed = new ArrayList<>();
        for (ContestEntry e : all) {
            if (!taking.contains(e)) {
                if (e.getStatus() == ContestEntryStatus.CHECKED_IN) {
                    freed.add(e.getGuildId());
                }
                e.out();
            }
        }
        freed.stream().sorted().forEach(guildId -> guilds.leaveTournament(guildId, contestId)); // guild rows in id order (database.md §5)
        Map<Long, Integer> ratings = guilds.ratings(taking.stream().map(ContestEntry::getGuildId).collect(Collectors.toList()),
                c.getStartsAt());
        List<ContestEntry> bySeed = new ArrayList<>(taking); // a stable sort: the same rating keeps the order of registration
        bySeed.sort(Comparator.comparing((ContestEntry e) -> ratings.get(e.getGuildId())).reversed());
        for (int i = 0; i < bySeed.size(); i++) {
            bySeed.get(i).seated(i + 1);
        }
        List<Long> seeded = bySeed.stream().map(ContestEntry::getGuildId).collect(Collectors.toList());
        brackets.saveAll(Bracket.make(contestId, seeded, c.getStartsAt(), now));
        c.seated(TournamentRules.plannedEnd(c.getStartsAt(), Bracket.size(seeded.size())));
        log.info("Contest {} (tournament): {} guilds seated, {} out, a bracket of {}", contestId, seeded.size(),
                all.size() - seeded.size(), Bracket.size(seeded.size()));
        return true;
    }

    /** The admin: the entries with their rosters, in the order of registration; empty for other contests. */
    public List<EntryInfo> entriesOf(long contestId) {
        return transactions.run(() -> {
            Contest c = contests.findById(contestId).orElseThrow(() -> Contests.notFound(contestId));
            return c.getType() == ContestType.TOURNAMENT ? entries(c, true) : Collections.<EntryInfo>emptyList();
        });
    }

    /** The admin: every slot of the bracket; empty before the seating and for other contests. */
    public List<SlotInfo> bracketOf(long contestId) {
        return transactions.run(() -> {
            if (!contests.existsById(contestId)) {
                throw Contests.notFound(contestId);
            }
            return bracket(contestId);
        });
    }

    /** The entries in the order of registration; with the rosters for the admin. */
    public List<EntryInfo> entries(Contest c, boolean withRosters) {
        List<ContestEntry> all = entries.findByContestIdOrderByRegisteredAtAscGuildIdAsc(c.getId());
        Map<Long, GuildBadge> found = guilds.badges(all.stream().map(ContestEntry::getGuildId).collect(Collectors.toList()));
        Map<Long, List<Long>> byGuild = new HashMap<>();
        if (withRosters) {
            for (ContestRoster r : rosters.findByContestIdOrderByGuildIdAscSubstituteAscAccountIdAsc(c.getId())) {
                byGuild.computeIfAbsent(r.getGuildId(), g -> new ArrayList<>()).add(r.getAccountId());
            }
        }
        List<EntryInfo> out = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            ContestEntry e = all.get(i);
            out.add(info(c, e, i + 1, found.get(e.getGuildId()), withRosters ? byGuild.getOrDefault(e.getGuildId(), new ArrayList<>())
                    : null));
        }
        return out;
    }

    /** A guild's entry with its roster; null if it has none. */
    public EntryInfo entry(Contest c, long guildId, boolean withRoster) {
        return entries(c, false).stream().filter(e -> e.getGuild().getGuildId() == guildId).findFirst()
                .map(e -> withRoster ? new EntryInfo(e.getGuild(), e.getStatus(), e.getPosition(), e.isWaiting(), e.getSeed(),
                        e.getRegisteredAt(), rosters.findByContestIdAndGuildIdOrderBySubstituteAscAccountIdAsc(c.getId(), guildId).stream()
                                .map(ContestRoster::getAccountId).collect(Collectors.toList())) : e)
                .orElse(null);
    }

    /** Every slot, round by round. */
    public List<SlotInfo> bracket(long contestId) {
        List<ContestBracket> slots = brackets.findByContestIdOrderByRoundAscSlotAsc(contestId);
        Set<Long> ids = new LinkedHashSet<>();
        for (ContestBracket b : slots) {
            if (b.getGuildA() != null) {
                ids.add(b.getGuildA());
            }
            if (b.getGuildB() != null) {
                ids.add(b.getGuildB());
            }
        }
        Map<Long, GuildBadge> found = guilds.badges(ids);
        return slots.stream().map(b -> new SlotInfo(b.getRound(), b.getSlot(), b.getGuildA() == null ? null : found.get(b.getGuildA()),
                b.getGuildB() == null ? null : found.get(b.getGuildB()), b.getWinsA(), b.getWinsB(), b.getWinnerGuildId(), b.getStartsAt(),
                b.getStatus(), b.getDecidedAt())).collect(Collectors.toList());
    }

    private EntryInfo info(Contest c, ContestEntry e, int position, GuildBadge guild, List<Long> roster) {
        boolean waiting = c.getStatus() == ContestStatus.REGISTRATION && position > c.getMaxGuilds();
        return new EntryInfo(guild, e.getStatus(), position, waiting, e.getSeed(), e.getRegisteredAt(), roster);
    }

    /**
     * A leader or a vice of an active guild, for a published tournament. Checked before the tournament's row is locked, so a request
     * that is refused never holds that lock; the contest is read as a value, so its entity comes fresh with the lock.
     */
    private GuildsForContests.Place leading(long me, long contestId) {
        if (!contests.publishedTypeOf(contestId).filter(ContestType.TOURNAMENT::equals).isPresent()) {
            throw Contests.notFound(contestId); // players see only a published tournament
        }
        GuildsForContests.Place place = guilds.placeOf(me).orElseThrow(Tournaments::noGuild);
        if (!place.isLeads()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "GUILD_NOT_ALLOWED", "Only the leader and the vices can do this");
        }
        return place;
    }

    private Contest lock(long contestId) {
        return contests.lockById(contestId).orElseThrow(() -> Contests.notFound(contestId));
    }

    /** The roster as given, checked: its size, each player once, members of the guild for guild.treasury-member-hours. */
    private List<Long> roster(Contest c, long guildId, List<Long> accountIds, Instant now) {
        int starters = TournamentRules.read(json.tree(c.getRules())).getPlayersPerSide();
        if (accountIds == null || accountIds.contains(null) || new LinkedHashSet<>(accountIds).size() != accountIds.size()) {
            throw invalid("accountIds: each player once");
        }
        if (accountIds.size() < starters || accountIds.size() > starters + TournamentRules.SUBSTITUTES) {
            throw invalid("accountIds: " + starters + " to " + (starters + TournamentRules.SUBSTITUTES) + " players");
        }
        Map<Long, Instant> joined = guilds.joinedAt(guildId, accountIds);
        Instant by = now.minus(guildSettings.treasuryMemberTime());
        for (Long account : accountIds) {
            Instant at = joined.get(account);
            if (at == null) {
                throw invalid("accountIds: " + account + " isn't a member of your guild");
            }
            if (at.isAfter(by)) {
                throw invalid("accountIds: " + account + " is in the guild for less than " + guildSettings.treasuryMemberTime().toHours()
                        + " h");
            }
        }
        return accountIds;
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> name(Contest c) {
        return json.read(c.getName(), Map.class);
    }

    private static ApiException noGuild() {
        return new ApiException(HttpStatus.NOT_FOUND, "GUILD_NONE", "You aren't in a guild");
    }

    private static ApiException notEntered() {
        return new ApiException(HttpStatus.NOT_FOUND, "CONTEST_NOT_ENTERED", "Your guild isn't registered for this tournament");
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }
}
