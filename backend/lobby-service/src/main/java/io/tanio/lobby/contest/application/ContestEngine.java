package io.tanio.lobby.contest.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.GameDay;
import io.tanio.common.data.Json;
import io.tanio.common.data.Seasons;
import io.tanio.common.data.Transactions;
import io.tanio.common.events.ContestRewardIssued;
import io.tanio.common.events.Outbox;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestEntry;
import io.tanio.lobby.contest.domain.ContestEntryRepository;
import io.tanio.lobby.contest.domain.ContestMemberScoreRepository;
import io.tanio.lobby.contest.domain.ContestPrize;
import io.tanio.lobby.contest.domain.ContestPrizeRepository;
import io.tanio.lobby.contest.domain.ContestPrizes;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.ContestType;
import io.tanio.lobby.guild.application.GuildBadge;
import io.tanio.lobby.guild.application.GuildNews;
import io.tanio.lobby.guild.application.GuildTreasury;
import io.tanio.lobby.guild.application.GuildsForContests;
import io.tanio.lobby.guild.application.GuildsForContests.SeasonRow;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/**
 * The contest engine (guild-battles.md §5, D184): one bounded run every 30 s (ContestJob). Each step locks the contest row or the prize
 * row and checks its status first, so a step that a crash cut off repeats nothing, and two runs at once do each thing once.
 *
 * <ol>
 * <li>while contests are on, the SEASON contest of the running season is made (season_key is unique)</li>
 * <li>a tournament in REGISTRATION is seated 5 min before its start: the checked-in guilds and the bracket, or cancelled with fewer
 *     than 4 ({@link Tournaments#seatDue})</li>
 * <li>every running tournament runs its bracket: the slots that are due, their games, and after the final the places and a prize
 *     row per placed guild, with CLOSING ({@link TournamentRunner#runDue})</li>
 * <li>a RUNNING season or points event whose end has come closes: its places and one prize row per placed guild, with CLOSING, in
 *     one transaction. A season waits until no guild match made before its end is open (its result may still count), at most
 *     close-after-minutes; a points event closes 10 min after its window</li>
 * <li>prize rows, at most 200 a run, one transaction each: the treasury income (reason CONTEST), a box event per player who took
 *     part, notify CONTEST_PRIZE to the guild's members; a guild that is gone gets nothing; paid_at in both cases</li>
 * <li>a CLOSING contest without unpaid rows: FINISHED, with the news post of its places 1 to 3</li>
 * <li>the room reserve: the rooms that the tournament games due within contest.room-reserve-minutes need, kept free by the room
 *     choice ({@link TournamentReserve}, D188)</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContestEngine {

    static final String PLAYER = "player";
    static final String PRIZE_NOTICE = "CONTEST_PRIZE";
    private static final int PRIZE_ROWS = 200;
    private static final int CONTESTS = 10;
    /** A points event closes this long after its window: results of matches that ended inside it may still be on their way. */
    static final Duration POINTS_CLOSE_AFTER = Duration.ofMinutes(10);

    private final ContestRepository contests;
    private final ContestEntryRepository entries;
    private final ContestPrizeRepository prizes;
    private final ContestMemberScoreRepository scores;
    private final GuildsForContests guilds;
    private final Tournaments tournaments;
    private final TournamentRunner runner;
    private final TournamentReserve reserve;
    private final GuildTreasury treasury;
    private final ContestSettings settings;
    private final Seasons seasons;
    private final GameDay gameDay;
    private final Outbox outbox;
    private final Json json;
    private final ApplicationEventPublisher events;
    private final Transactions transactions;
    private final Clock clock;

    /** What a guild hears when its prize is paid: the contest, its place, the blue gems, and whether its players got a box. */
    @Value
    public static class PrizeNotice {
        long contestId;
        Map<String, String> name;
        int place;
        long treasuryBlue;
        boolean box;
    }

    /**
     * One run; a step that fails is in the log and tries again in the next run, without holding up the others. The steps are public
     * for the tests.
     */
    public String run() {
        Instant now = clock.instant();
        List<String> done = new ArrayList<>();
        step("the season contest", () -> makeSeason(now).ifPresent(key -> done.add("made " + key)));
        step("the seating", () -> count(done, "seated", tournaments.seatDue(now)));
        step("the tournaments", () -> count(done, "bracket changes", runner.runDue(now)));
        step("the close", () -> count(done, "closed", closeDue(now)));
        step("the prizes", () -> count(done, "paid", pay(now)));
        step("the end", () -> count(done, "finished", finish(now)));
        step("the room reserve", () -> reserve.count(now)); // not a change: RoomReserve logs it
        return done.isEmpty() ? "nothing to do" : String.join(", ", done);
    }

    /** @return the key of the season contest made now */
    public Optional<String> makeSeason(Instant now) {
        if (!settings.enabled()) {
            return Optional.empty();
        }
        int number = seasons.number(gameDay.of(now));
        Optional<LocalDate> first = seasons.firstDayOf(number);
        Optional<LocalDate> next = seasons.firstDayOf(number + 1);
        String key = Seasons.key(number);
        if (!first.isPresent() || !next.isPresent() || contests.existsBySeasonKey(key)) {
            return Optional.empty();
        }
        Map<String, String> name = new HashMap<>();
        name.put("en", "Season " + key);
        name.put("ko", "시즌 " + key);
        try {
            Contest c = transactions.run(() -> contests.saveAndFlush(Contest.season(key, json.write(name),
                    ContestPrizes.seasonDefault().toJson().toString(), gameDay.start(first.get()), gameDay.start(next.get()), now)));
            log.info("Contest {}: the season contest {} is made, {} to {}", c.getId(), key, c.getStartsAt(), c.getEndsAt());
            return Optional.of(key);
        } catch (DataIntegrityViolationException e) {
            return Optional.empty(); // another lobby made it just now
        }
    }

    /** @return the contests that closed now (CLOSING) */
    public int closeDue(Instant now) {
        List<Contest> due = new ArrayList<>(contests.findByTypeAndStatusAndEndsAtLessThanEqualOrderByEndsAt(ContestType.SEASON,
                ContestStatus.RUNNING, now, PageRequest.of(0, CONTESTS)));
        due.addAll(contests.findByTypeAndStatusAndEndsAtLessThanEqualOrderByEndsAt(ContestType.POINTS, ContestStatus.RUNNING,
                now.minus(POINTS_CLOSE_AFTER), PageRequest.of(0, CONTESTS)));
        int closed = 0;
        for (Contest c : due) {
            try {
                if (c.getType() == ContestType.SEASON ? closeSeason(c, now) : closePoints(c, now)) {
                    closed++;
                }
            } catch (RuntimeException e) {
                log.error("Contest {}: the close failed, the next run tries again", c.getId(), e);
            }
        }
        return closed;
    }

    /**
     * The close of a season (§5.1): the active guilds with seasonMinWars ranked wars in the season row, by the season rating, then
     * more ranked wars, then the guild id. Each gets its tier's and its place's blue gems, and the box of the contest if it has one.
     */
    private boolean closeSeason(Contest c, Instant now) {
        boolean late = !now.isBefore(c.getEndsAt().plus(settings.closeAfter()));
        if (!late && guilds.openRatedMatchMadeBefore(c.getEndsAt())) {
            return false; // its result may still count for the season
        }
        return transactions.run(() -> {
            Contest contest = contests.lockById(c.getId()).orElseThrow(IllegalStateException::new);
            if (contest.getStatus() != ContestStatus.RUNNING) {
                return false;
            }
            ContestPrizes rules = ContestPrizes.read(json.tree(contest.getPrizes()), ContestType.SEASON);
            String box = rules.getBox() == null ? null : rules.getBox().toJson().toString();
            List<SeasonRow> order = guilds.seasonOrder(contest.getSeasonKey(), settings.seasonMinWars(), 0);
            List<ContestEntry> placed = new ArrayList<>();
            List<ContestPrize> rows = new ArrayList<>();
            for (int i = 0; i < order.size(); i++) {
                SeasonRow row = order.get(i);
                int place = i + 1;
                placed.add(ContestEntry.placed(contest.getId(), row.getGuildId(), row.getRating(), place, now));
                rows.add(ContestPrize.of(contest.getId(), row.getGuildId(), place, rules.blue(place, row.tier()), box));
            }
            entries.saveAll(placed);
            prizes.saveAll(rows);
            contest.closing();
            log.info("Contest {} ({}): CLOSING, {} guilds placed{}", contest.getId(), contest.getSeasonKey(), rows.size(),
                    late ? ", " + settings.closeAfter().toMinutes() + " min after its end" : "");
            return true;
        });
    }

    /**
     * The close of a points event (§5.2), {@link #POINTS_CLOSE_AFTER} after its window, so late results still count: the active
     * guilds with points, by points, then the guild id; a guild that is gone is out. Each placed guild gets its place's blue gems and
     * the box of the contest if it has one. The lock waits for the counting that runs now (it reads the status with a shared lock).
     */
    private boolean closePoints(Contest c, Instant now) {
        return transactions.run(() -> {
            Contest contest = contests.lockById(c.getId()).orElseThrow(IllegalStateException::new);
            if (contest.getStatus() != ContestStatus.RUNNING) {
                return false;
            }
            ContestPrizes rules = ContestPrizes.read(json.tree(contest.getPrizes()), ContestType.POINTS);
            String box = rules.getBox() == null ? null : rules.getBox().toJson().toString();
            List<ContestEntry> all = entries.findByContestIdAndPointsGreaterThanOrderByPointsDescGuildIdAsc(contest.getId(), 0,
                    Pageable.unpaged());
            Set<Long> active = guilds.activeOf(all.stream().map(ContestEntry::getGuildId).collect(Collectors.toList()));
            List<ContestPrize> rows = new ArrayList<>();
            for (ContestEntry e : all) {
                Integer place = active.contains(e.getGuildId()) ? rows.size() + 1 : null;
                e.closed(place);
                if (place != null) {
                    rows.add(ContestPrize.of(contest.getId(), e.getGuildId(), place, rules.blue(place, null), box));
                }
            }
            prizes.saveAll(rows);
            contest.closing();
            log.info("Contest {} (points): CLOSING, {} guilds placed, {} gone", contest.getId(), rows.size(), all.size() - rows.size());
            return true;
        });
    }

    /** @return the prize rows paid now */
    public int pay(Instant now) {
        List<Long> closing = contests.findByStatusOrderById(ContestStatus.CLOSING, PageRequest.of(0, CONTESTS)).stream()
                .map(Contest::getId).collect(Collectors.toList());
        if (closing.isEmpty()) {
            return 0;
        }
        int paid = 0;
        List<ContestPrize> unpaid = prizes.findByContestIdInAndPaidAtIsNullOrderByContestIdAscPlaceAsc(closing,
                PageRequest.of(0, PRIZE_ROWS));
        for (ContestPrize row : unpaid) {
            try {
                if (transactions.run(() -> payOne(row.getContestId(), row.getGuildId(), now))) {
                    paid++;
                }
            } catch (RuntimeException e) {
                log.warn("Contest {}: the prize of guild {} isn't paid now, the next run tries again: {}", row.getContestId(),
                        row.getGuildId(), e.toString());
            }
        }
        return paid;
    }

    private boolean payOne(long contestId, long guildId, Instant now) {
        ContestPrize prize = prizes.lock(contestId, guildId).filter(p -> p.getPaidAt() == null).orElse(null);
        if (prize == null) {
            return false; // another run paid it
        }
        Contest contest = contests.findById(contestId).orElseThrow(IllegalStateException::new);
        boolean active = treasury.contestPrize(guildId, prize.getTreasuryBlue(), contestId);
        int boxes = 0;
        if (active && prize.getBoxReward() != null) {
            JsonNode reward = json.tree(prize.getBoxReward());
            int days = ContestPrizes.read(json.tree(contest.getPrizes()), contest.getType()).getBoxDays();
            Instant expiresAt = now.plus(Duration.ofDays(days));
            for (long account : playersOf(contest, guildId)) {
                outbox.publish(account, new ContestRewardIssued(contestId, reward, expiresAt), PLAYER);
                boxes++;
            }
        }
        if (active) {
            PrizeNotice notice = new PrizeNotice(contestId, name(contest), prize.getPlace(), prize.getTreasuryBlue(), boxes > 0);
            events.publishEvent(new GuildNews.Notify(guilds.members(guildId), PRIZE_NOTICE, notice));
        }
        if (active) {
            prize.paid(now);
        } else {
            prize.paidNothing(now);
        }
        log.info("Contest {}: guild {} ({}place {}): {} blue, {} boxes", contestId, guildId, active ? "" : "gone, nothing; ",
                prize.getPlace(), prize.getTreasuryBlue(), boxes);
        return true;
    }

    /**
     * Who took part: in a season the guild's starters who played a rated war that ended in it; in a points event the players with
     * points for the guild (also one who left it since); in a tournament its starters who played one of its games to the end.
     */
    private List<Long> playersOf(Contest contest, long guildId) {
        if (contest.getType() == ContestType.SEASON) {
            return guilds.ratedPlayers(guildId, contest.getStartsAt(), contest.getEndsAt());
        }
        if (contest.getType() == ContestType.POINTS) {
            return scores.accountsOf(contest.getId(), guildId).stream().map(Number::longValue).collect(Collectors.toList());
        }
        return guilds.contestPlayers(contest.getId(), guildId); // a tournament: who played one of its games to the end
    }

    /** @return the contests that ended now (FINISHED) */
    public int finish(Instant now) {
        int finished = 0;
        for (Contest c : contests.findByStatusOrderById(ContestStatus.CLOSING, PageRequest.of(0, CONTESTS))) {
            if (prizes.existsByContestIdAndPaidAtIsNull(c.getId())) {
                continue;
            }
            try {
                if (transactions.run(() -> finishOne(c.getId(), now))) {
                    finished++;
                    log.info("Contest {}: FINISHED", c.getId());
                }
            } catch (RuntimeException e) {
                log.error("Contest {}: the end failed, the next run tries again", c.getId(), e);
            }
        }
        return finished;
    }

    private boolean finishOne(long contestId, Instant now) {
        Contest contest = contests.lockById(contestId).orElseThrow(IllegalStateException::new);
        if (contest.getStatus() != ContestStatus.CLOSING || prizes.existsByContestIdAndPaidAtIsNull(contestId)) {
            return false;
        }
        contest.finished();
        outbox.publish(-contestId, ContestNews.end(contest, name(contest), firstPlaces(contestId), now), PLAYER);
        return true;
    }

    /** The guilds of the places 1 to 3 by place: a tournament has two of the 3rd place. */
    private List<Map.Entry<Integer, String>> firstPlaces(long contestId) {
        List<ContestEntry> top = entries.findByContestIdAndFinalPlaceLessThanEqualOrderByFinalPlaceAscGuildIdAsc(contestId, 3);
        Map<Long, GuildBadge> found = guilds.badges(top.stream().map(ContestEntry::getGuildId).collect(Collectors.toList()));
        return top.stream().map(e -> new AbstractMap.SimpleImmutableEntry<>(e.getFinalPlace(), shown(found.get(e.getGuildId()))))
                .collect(Collectors.toList());
    }

    /** [TAG] Name; a disbanded guild has no tag any more. */
    private static String shown(GuildBadge g) {
        return g.getTag() == null ? g.getName() : "[" + g.getTag() + "] " + g.getName();
    }

    @SuppressWarnings("unchecked")
    Map<String, String> name(Contest contest) {
        return json.read(contest.getName(), Map.class);
    }

    private static void count(List<String> done, String what, int n) {
        if (n > 0) {
            done.add(what + " " + n);
        }
    }

    private static void step(String what, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException e) {
            log.error("Contests: {} failed, the next run tries again", what, e);
        }
    }
}
