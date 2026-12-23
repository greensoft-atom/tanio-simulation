package io.tanio.lobby.contest.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Json;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestEntry;
import io.tanio.lobby.contest.domain.ContestEntryRepository;
import io.tanio.lobby.contest.domain.ContestMemberScore;
import io.tanio.lobby.contest.domain.ContestMemberScoreRepository;
import io.tanio.lobby.contest.domain.ContestPrize;
import io.tanio.lobby.contest.domain.ContestPrizeRepository;
import io.tanio.lobby.contest.domain.ContestPrizes;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.ContestType;
import io.tanio.lobby.guild.application.GuildsForContests;
import io.tanio.lobby.guild.application.GuildsForContests.SeasonRow;
import io.tanio.lobby.guild.domain.GuildTier;
import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * The contests for the players (guild-battles.md §5, D184, D185, D186): the list (running, coming, the last 10 ended) and one contest
 * with its rules, prizes, standings, my guild and (a points event) my points, (a tournament) its entries, my entry and its bracket.
 * Drafts are nobody's business but the admin's. The order of a running season is read at most every 30 s per lobby (it reads every
 * season row), and gives my guild's place too, also beyond the first 100.
 */
@Service
@RequiredArgsConstructor
public class ContestViews {

    static final Duration FRESH = Duration.ofSeconds(30);
    /** The first 100 of a running points event are read again after this time. */
    static final Duration POINTS_FRESH = Duration.ofSeconds(10);
    static final int ENDED = 10;
    private static final List<ContestStatus> OPEN = Arrays.asList(ContestStatus.REGISTRATION, ContestStatus.RUNNING,
            ContestStatus.CLOSING);
    private static final List<ContestStatus> DONE = Arrays.asList(ContestStatus.FINISHED, ContestStatus.CANCELLED);

    private final ContestRepository contests;
    private final ContestEntryRepository entries;
    private final ContestPrizeRepository prizes;
    private final ContestMemberScoreRepository scores;
    private final GuildsForContests guilds;
    private final Contests admin;
    private final ContestEngine engine;
    private final Tournaments tournaments;
    private final ContestSettings settings;
    private final Json json;
    private final Transactions transactions;
    private final Clock clock;
    /** The order of a running season by its key, with its time and the minimum of wars it was read with. */
    private final Map<String, SeasonOrder> orders = new ConcurrentHashMap<>();
    /** The standings of a running points event by its id, with their time. */
    private final Map<Long, PointsTop> tops = new ConcurrentHashMap<>();

    /** A contest in a list. */
    @Value
    public static class ContestCard {
        long contestId;
        ContestType type;
        String seasonKey;
        Map<String, String> name;
        ContestStatus status;
        StatPolicy statPolicy;
        int minGuildLevel;
        Integer maxGuilds;
        Instant registrationOpensAt;
        Instant registrationClosesAt;
        Instant startsAt;
        Instant endsAt;
    }

    /** GET /social/contests: running (and closing, while the prizes are paid), coming, and the last 10 that ended. */
    @Value
    public static class ContestList {
        List<ContestCard> running;
        List<ContestCard> coming;
        List<ContestCard> ended;
    }

    /** GET /social/contests/{id}. */
    @Value
    public static class ContestView {
        ContestCard contest;
        JsonNode rules;
        JsonNode prizes;
        /** The first 100: of a running season the order now with the prize each place would get; from the close the places. */
        List<ContestStanding> standings;
        /** Null without a guild, before the contest counts and after a cancel. */
        MyGuild myGuild;
        /** A points event: my points, for the guild of my first points (0 before them); else null. */
        Long myPoints;
        /** A tournament: the entries in the order of registration, without rosters; else null. */
        List<Tournaments.EntryInfo> entries;
        /** A tournament: my guild's entry with its roster; null without one. */
        Tournaments.EntryInfo myEntry;
        /** A tournament: every slot from the seating on, round by round (empty before); else null. */
        List<Tournaments.SlotInfo> bracket;
    }

    /** My guild in a contest. */
    @Value
    public static class MyGuild {
        long guildId;
        /**
         * Null while it isn't placed (a season: fewer ranked wars than needed; a points event: no points). A running points event beyond
         * the first 100: counted among all guilds with more points, also those that are gone.
         */
        Integer place;
        /** A season: its season rating, 0 without one; a points event: the points of its best members. */
        long points;
        Integer rankedWars;
        GuildTier tier;
        /**
         * A running season: the ranked wars it still needs for a place, 0 if it has them (place null with 0: placed within 30 s);
         * null once the season is over.
         */
        Integer warsNeeded;
        /** The prize of its place: what it would get now, or what it got (0 for a guild that was gone at the payment). */
        long treasuryBlue;
        /** Boxes for its members who took part (a season: who played a rated war in it). */
        boolean box;
        Instant paidAt;
    }

    @Value
    private static class PointsTop {
        Instant readAt;
        List<ContestStanding> rows;
    }

    @Value
    private static class SeasonOrder {
        Instant readAt;
        int minWars;
        List<SeasonRow> rows;
    }

    public ContestList list() {
        Instant now = clock.instant();
        return transactions.run(() -> {
            List<ContestCard> running = new ArrayList<>();
            List<ContestCard> coming = new ArrayList<>();
            for (Contest c : contests.findByStatusInAndPublishedAtIsNotNullOrderByStartsAtAscIdAsc(OPEN)) {
                boolean ahead = c.getStatus() == ContestStatus.REGISTRATION || c.getStartsAt().isAfter(now);
                (ahead ? coming : running).add(card(c));
            }
            List<ContestCard> ended = contests.findByStatusInAndPublishedAtIsNotNullOrderByEndsAtDescIdDesc(DONE,
                    PageRequest.of(0, ENDED)).stream()
                    .map(this::card).collect(Collectors.toList());
            return new ContestList(running, coming, ended);
        });
    }

    /** @throws ApiException CONTEST_NOT_FOUND, also for a draft (a cancelled one too) */
    public ContestView view(long me, long contestId) {
        return transactions.run(() -> {
            Contest c = admin.find(contestId);
            if (!c.isPublished()) {
                throw Contests.notFound(contestId);
            }
            List<ContestStanding> standings = Collections.emptyList();
            MyGuild mine = null;
            boolean running = c.getStatus() == ContestStatus.RUNNING;
            boolean closed = c.getStatus() == ContestStatus.CLOSING || c.getStatus() == ContestStatus.FINISHED;
            Long guildId = running || closed ? guilds.guildOf(me).orElse(null) : null;
            if (c.getType() == ContestType.SEASON && running) {
                List<SeasonRow> order = seasonOrder(c.getSeasonKey());
                standings = admin.seasonStandings(c, order);
                mine = guildId == null ? null : inSeason(c, order, guildId);
            } else if (c.getType() == ContestType.POINTS && running) {
                standings = pointsTop(c);
                mine = guildId == null ? null : inPoints(c, standings, guildId);
            } else if (closed) { // a tournament too: its places from the end of the final
                standings = admin.placed(c);
                mine = guildId == null ? null : placed(c, guildId);
            }
            Long myPoints = c.getType() != ContestType.POINTS ? null
                    : scores.findById(new ContestMemberScore.Key(c.getId(), me)).map(ContestMemberScore::getPoints).orElse(0L);
            if (c.getType() != ContestType.TOURNAMENT) {
                return new ContestView(card(c), json.tree(c.getRules()), json.tree(c.getPrizes()), standings, mine, myPoints, null,
                        null, null);
            }
            Long myGuild = guilds.guildOf(me).orElse(null);
            return new ContestView(card(c), json.tree(c.getRules()), json.tree(c.getPrizes()), standings, mine, null,
                    tournaments.entries(c, false), myGuild == null ? null : tournaments.entry(c, myGuild, true),
                    tournaments.bracket(c.getId()));
        });
    }

    /**
     * The whole order of a running season, read again after {@link #FRESH} or when the minimum of wars changed. Two seasons may run
     * at once for a while (the old one waits for its close), so each has its own copy; one request reads it again, the others wait.
     */
    private List<SeasonRow> seasonOrder(String season) {
        SeasonOrder cached = orders.get(season);
        return fresh(cached) ? cached.getRows() : readOrder(season);
    }

    private synchronized List<SeasonRow> readOrder(String season) {
        SeasonOrder cached = orders.get(season);
        if (fresh(cached)) {
            return cached.getRows(); // read by the request before this one
        }
        Instant now = clock.instant();
        int minWars = settings.seasonMinWars();
        List<SeasonRow> rows = Collections.unmodifiableList(guilds.seasonOrder(season, minWars, 0));
        orders.values().removeIf(o -> !fresh(o)); // a season that nobody looks at any more
        orders.put(season, new SeasonOrder(now, minWars, rows));
        return rows;
    }

    /**
     * The first 100 of a running points event, read again after {@link #POINTS_FRESH}: an index read, but players may look often. Two
     * requests at once may both read it; that's cheap.
     */
    private List<ContestStanding> pointsTop(Contest c) {
        Instant now = clock.instant();
        PointsTop cached = tops.get(c.getId());
        if (cached != null && now.isBefore(cached.getReadAt().plus(POINTS_FRESH))) {
            return cached.getRows();
        }
        List<ContestStanding> rows = Collections.unmodifiableList(admin.pointsStandings(c));
        tops.values().removeIf(t -> !now.isBefore(t.getReadAt().plus(POINTS_FRESH))); // events that nobody looks at any more
        tops.put(c.getId(), new PointsTop(now, rows));
        return rows;
    }

    private boolean fresh(SeasonOrder order) {
        return order != null && clock.instant().isBefore(order.getReadAt().plus(FRESH)) && order.getMinWars() == settings.seasonMinWars();
    }

    private MyGuild inSeason(Contest c, List<SeasonRow> order, long guildId) {
        int minWars = settings.seasonMinWars();
        ContestPrizes rules = ContestPrizes.read(json.tree(c.getPrizes()), c.getType());
        for (int i = 0; i < order.size(); i++) {
            SeasonRow row = order.get(i);
            if (row.getGuildId() == guildId) {
                return new MyGuild(guildId, i + 1, row.getRating(), row.getRankedWars(), row.tier(), 0, rules.blue(i + 1, row.tier()),
                        rules.getBox() != null, null);
            }
        }
        SeasonRow row = guilds.seasonRows(c.getSeasonKey(), Collections.singletonList(guildId)).get(guildId);
        int wars = row == null ? 0 : row.getRankedWars();
        Integer needed = clock.instant().isBefore(c.getEndsAt()) ? Math.max(0, minWars - wars) : null; // over: no war counts any more
        return new MyGuild(guildId, null, row == null ? 0 : row.getRating(), wars, row == null ? null : row.tier(), needed, 0, false,
                null);
    }

    /** A running points event: the place among the first 100, else counted (see {@link MyGuild#place}). */
    private MyGuild inPoints(Contest c, List<ContestStanding> top, long guildId) {
        for (ContestStanding s : top) {
            if (s.getGuild().getGuildId() == guildId) {
                return new MyGuild(guildId, s.getPlace(), s.getPoints(), null, null, null, s.getTreasuryBlue(), s.isBox(), null);
            }
        }
        long points = entries.findById(new ContestEntry.Key(c.getId(), guildId)).map(ContestEntry::getPoints).orElse(0L);
        if (points <= 0) {
            return new MyGuild(guildId, null, 0, null, null, null, 0, false, null);
        }
        int place = (int) (entries.countByContestIdAndPointsGreaterThan(c.getId(), points)
                + entries.countByContestIdAndPointsAndGuildIdLessThan(c.getId(), points, guildId)) + 1;
        ContestPrizes rules = ContestPrizes.read(json.tree(c.getPrizes()), c.getType());
        return new MyGuild(guildId, place, points, null, null, null, rules.blue(place, null), rules.getBox() != null, null);
    }

    private MyGuild placed(Contest c, long guildId) {
        ContestEntry entry = entries.findById(new ContestEntry.Key(c.getId(), guildId)).orElse(null);
        if (entry == null || entry.getFinalPlace() == null) {
            return new MyGuild(guildId, null, entry == null ? 0 : entry.getPoints(), null, null, null, 0, false, null);
        }
        ContestPrize prize = prizes.findById(new ContestPrize.Key(c.getId(), guildId)).orElse(null);
        boolean isSeason = c.getType() == ContestType.SEASON;
        SeasonRow row = isSeason ? guilds.seasonRows(c.getSeasonKey(), Collections.singletonList(guildId)).get(guildId) : null;
        return new MyGuild(guildId, entry.getFinalPlace(), entry.getPoints(), row == null ? null : row.getRankedWars(),
                isSeason ? GuildTier.of((int) entry.getPoints()) : null, null, prize == null ? 0 : prize.getTreasuryBlue(),
                prize != null && prize.getBoxReward() != null, prize == null ? null : prize.getPaidAt());
    }

    private ContestCard card(Contest c) {
        return new ContestCard(c.getId(), c.getType(), c.getSeasonKey(), engine.name(c), c.getStatus(),
                c.getStatPolicy(), c.getMinGuildLevel(), c.getMaxGuilds(), c.getRegistrationOpensAt(),
                c.getRegistrationClosesAt(), c.getStartsAt(), c.getEndsAt());
    }
}
