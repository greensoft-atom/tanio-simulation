package io.tanio.lobby.contest.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Json;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.Outbox;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestEntry;
import io.tanio.lobby.contest.domain.ContestEntryRepository;
import io.tanio.lobby.contest.domain.ContestPrize;
import io.tanio.lobby.contest.domain.ContestPrizeRepository;
import io.tanio.lobby.contest.domain.ContestPrizes;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.ContestType;
import io.tanio.lobby.contest.domain.PointsRules;
import io.tanio.lobby.guild.application.GuildBadge;
import io.tanio.lobby.guild.application.GuildsForContests;
import io.tanio.lobby.guild.application.GuildsForContests.SeasonRow;
import io.tanio.lobby.guild.domain.GuildTier;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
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
 * The contests for the admin (administration.md §4.5, D184, D185): the list, one contest, its standings, a new points event, a change,
 * the publish and the cancel. The engine ({@link ContestEngine}) does the rest; both lock the contest row, so a change and a close never
 * cross.
 */
@Service
@RequiredArgsConstructor
public class Contests {

    /** The standings show the first places only; the details count all prize rows. */
    public static final int STANDINGS = 100;
    static final int NAME_LENGTH = 60;
    /** The guild levels (guild.md §2). */
    static final int MAX_GUILD_LEVEL = 20;
    /** The longest window of a points event. */
    static final Duration MAX_WINDOW = Duration.ofDays(14);
    /** The entries read at once for the standings of a running points event (guilds that are gone are skipped). */
    private static final int PAGE = 200;
    private static final List<String> LANGUAGES = Arrays.asList("en", "ko");

    private final ContestRepository contests;
    private final ContestEntryRepository entries;
    private final ContestPrizeRepository prizes;
    private final GuildsForContests guilds;
    private final ContestSettings settings;
    private final ContestEngine engine;
    private final Outbox outbox;
    private final Json json;
    private final Transactions transactions;
    private final Clock clock;

    /** The newest first. */
    public PageResponse<ContestInfo> list(PageQuery page) {
        return transactions.run(() -> page.answer(contests.findByIdLessThanOrderByIdDesc(page.beforeId(), page.rows()), this::info,
                Contest::getId));
    }

    /** @throws ApiException CONTEST_NOT_FOUND */
    public ContestInfo details(long contestId) {
        return transactions.run(() -> {
            Contest c = find(contestId);
            return info(c, prizes.countByContestId(contestId), prizes.countByContestIdAndPaidAtIsNotNull(contestId));
        });
    }

    /**
     * A new points event (§5.2), a draft until it is published; it may be made while contests are off. Tournaments come with step
     * 5f, and the lobby makes the season contest itself. Without prizes it gets the default ones (§6), without a level level 1.
     *
     * @throws ApiException VALIDATION_FAILED
     */
    public ContestInfo create(String type, ContestForm form, long adminId) {
        if (ContestType.TOURNAMENT.name().equals(type)) {
            throw invalid("Tournaments come with step 5f");
        }
        if (!ContestType.POINTS.name().equals(type)) {
            throw invalid("type: POINTS (the lobby makes the SEASON contest itself)");
        }
        if (form.getName() == null || form.getRules() == null || form.getStartsAt() == null || form.getEndsAt() == null) {
            throw invalid("A points event needs name, rules, startsAt and endsAt");
        }
        Instant now = clock.instant();
        window(form.getStartsAt(), form.getEndsAt(), now);
        String nameText = json.write(name(form.getName()));
        String rulesText = rules(form.getRules()).toJson().toString();
        ContestPrizes given = form.getPrizes() == null ? ContestPrizes.pointsDefault() : prizes(form.getPrizes(), ContestType.POINTS);
        int level = level(form.getMinGuildLevel() == null ? 1 : form.getMinGuildLevel());
        return transactions.run(() -> info(contests.saveAndFlush(Contest.points(nameText, rulesText, given.toJson().toString(), level,
                form.getStartsAt(), form.getEndsAt(), adminId, now))));
    }

    /**
     * A change of a contest that hasn't ended; what the form leaves out stays. A draft changes everything, a published contest only
     * its name and prizes (from its close on, its prize rows are written). Each part is checked by the rules of its type and saved in
     * its normal form.
     *
     * @return the contest as it was before
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_ENDED, CONTEST_NOT_DRAFT, VALIDATION_FAILED
     */
    public ContestInfo change(long contestId, ContestForm form) {
        if (form.isEmpty()) {
            throw invalid("Give what changes: name, prizes; of a draft also rules, minGuildLevel, startsAt, endsAt");
        }
        String nameText = form.getName() == null ? null : json.write(name(form.getName()));
        return transactions.run(() -> {
            Contest c = changeable(contestId);
            if (form.changesTheDraft() && c.getStatus() != ContestStatus.DRAFT) {
                throw notDraft(c, "only its name and prizes change");
            }
            ContestInfo before = info(c);
            String prizesText = form.getPrizes() == null ? null : prizes(form.getPrizes(), c.getType()).toJson().toString();
            String rulesText = form.getRules() == null ? null : rules(form.getRules()).toJson().toString();
            Integer level = form.getMinGuildLevel() == null ? null : level(form.getMinGuildLevel());
            Instant startsAt = form.getStartsAt() == null ? c.getStartsAt() : form.getStartsAt();
            Instant endsAt = form.getEndsAt() == null ? c.getEndsAt() : form.getEndsAt();
            if (!startsAt.equals(c.getStartsAt()) || !endsAt.equals(c.getEndsAt())) {
                window(startsAt, endsAt, clock.instant()); // the same window sent again (the admin page sends all) isn't checked
            }
            c.changed(nameText, prizesText);
            c.changedDraft(rulesText, level, form.getStartsAt(), form.getEndsAt());
            return before;
        });
    }

    /**
     * Publishes a draft points event: RUNNING (it counts inside its window) with the news post contest-(id)-open, shown until its end.
     * A start that isn't at least 10 s ahead (the counting reads the running events every 10 s) moves to the next whole minute after
     * that, so every guild has the same window and the post shows it.
     *
     * @return the contest as it was before
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_ENDED, CONTEST_NOT_DRAFT, CONTEST_OFF, VALIDATION_FAILED (its window is over)
     */
    public ContestInfo publish(long contestId) {
        return transactions.run(() -> {
            Contest c = changeable(contestId);
            if (c.getStatus() != ContestStatus.DRAFT) {
                throw notDraft(c, "it is published already");
            }
            if (!settings.enabled()) {
                throw new ApiException(HttpStatus.CONFLICT, "CONTEST_OFF", "Contests are off (contest.enabled 0): turn them on first");
            }
            Instant now = clock.instant();
            Instant first = firstCountingStart(now);
            Instant countsFrom = c.getStartsAt().isBefore(first) ? first : c.getStartsAt();
            if (!c.getEndsAt().isAfter(countsFrom)) {
                throw invalid("Its window is over (" + c.getEndsAt() + "): give it a new one first");
            }
            ContestInfo before = info(c);
            c.published(now, countsFrom);
            outbox.publish(-c.getId(), ContestNews.opened(c, engine.name(c), PointsRules.read(json.tree(c.getRules()))),
                    ContestEngine.PLAYER);
            return before;
        });
    }

    /**
     * Cancels a contest that hasn't ended: no places, no prizes. Players read the news post contest-(id)-cancel, unless it was a draft
     * they never saw. The season contest of a cancelled season is not made again.
     *
     * @return the contest as it was before
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_ENDED
     */
    public ContestInfo cancel(long contestId) {
        return transactions.run(() -> {
            Contest c = changeable(contestId);
            ContestInfo before = info(c);
            c.cancelled();
            if (c.isPublished()) {
                outbox.publish(-c.getId(), ContestNews.cancelled(c, engine.name(c), clock.instant()), ContestEngine.PLAYER);
            }
            return before;
        });
    }

    /**
     * The first {@link #STANDINGS} places. Running: the order now and the prize each place would get; from the close: the places as
     * written, with the prize and when it was paid. Drafts, cancelled contests and tournaments (step 5f): nothing.
     *
     * @throws ApiException CONTEST_NOT_FOUND
     */
    public List<ContestStanding> standings(long contestId) {
        return transactions.run(() -> {
            Contest c = find(contestId);
            if (c.getType() == ContestType.TOURNAMENT) {
                return new ArrayList<ContestStanding>();
            }
            if (c.getStatus() == ContestStatus.RUNNING) {
                return c.getType() == ContestType.SEASON
                        ? seasonStandings(c, guilds.seasonOrder(c.getSeasonKey(), settings.seasonMinWars(), STANDINGS))
                        : pointsStandings(c);
            }
            if (c.getStatus() == ContestStatus.CLOSING || c.getStatus() == ContestStatus.FINISHED) {
                return placed(c);
            }
            return new ArrayList<ContestStanding>();
        });
    }

    /** A running points event: the first {@link #STANDINGS} active guilds by points, then the guild id, with the prize of the place. */
    List<ContestStanding> pointsStandings(Contest c) {
        ContestPrizes rules = ContestPrizes.read(json.tree(c.getPrizes()), c.getType());
        List<ContestEntry> top = activeTop(c.getId());
        Map<Long, GuildBadge> found = guilds.badges(top.stream().map(ContestEntry::getGuildId).collect(Collectors.toList()));
        List<ContestStanding> out = new ArrayList<>();
        for (int i = 0; i < top.size(); i++) {
            ContestEntry e = top.get(i);
            out.add(new ContestStanding(i + 1, found.get(e.getGuildId()), e.getPoints(), null, null, rules.blue(i + 1, null),
                    rules.getBox() != null, null));
        }
        return out;
    }

    /** The first {@link #STANDINGS} guilds with points that are still active, as the close will place them. */
    private List<ContestEntry> activeTop(long contestId) {
        List<ContestEntry> out = new ArrayList<>();
        for (int page = 0; out.size() < STANDINGS; page++) {
            List<ContestEntry> rows = entries.findByContestIdAndPointsGreaterThanOrderByPointsDescGuildIdAsc(contestId, 0,
                    PageRequest.of(page, PAGE));
            Set<Long> active = guilds.activeOf(rows.stream().map(ContestEntry::getGuildId).collect(Collectors.toList()));
            rows.stream().filter(e -> active.contains(e.getGuildId())).limit(STANDINGS - out.size()).forEach(out::add);
            if (rows.size() < PAGE) {
                break;
            }
        }
        return out;
    }

    /** A running season: the first {@link #STANDINGS} guilds of this order, with the prize each place would get. */
    List<ContestStanding> seasonStandings(Contest c, List<SeasonRow> all) {
        ContestPrizes rules = ContestPrizes.read(json.tree(c.getPrizes()), c.getType());
        List<SeasonRow> order = all.subList(0, Math.min(all.size(), STANDINGS));
        Map<Long, GuildBadge> found = guilds.badges(order.stream().map(SeasonRow::getGuildId).collect(Collectors.toList()));
        List<ContestStanding> out = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) {
            SeasonRow row = order.get(i);
            GuildTier tier = row.tier();
            out.add(new ContestStanding(i + 1, found.get(row.getGuildId()), row.getRating(), row.getRankedWars(), tier,
                    rules.blue(i + 1, tier), rules.getBox() != null, null));
        }
        return out;
    }

    /** From the close on: the first {@link #STANDINGS} places as written, with the prize and when it was paid. */
    List<ContestStanding> placed(Contest c) {
        List<ContestEntry> top = entries.findByContestIdAndFinalPlaceNotNullOrderByFinalPlace(c.getId(), PageRequest.of(0, STANDINGS));
        List<Long> ids = top.stream().map(ContestEntry::getGuildId).collect(Collectors.toList());
        Map<Long, GuildBadge> found = guilds.badges(ids);
        Map<Long, ContestPrize> paid = prizes.findByContestIdAndGuildIdIn(c.getId(), ids).stream()
                .collect(Collectors.toMap(ContestPrize::getGuildId, Function.identity()));
        boolean isSeason = c.getType() == ContestType.SEASON;
        Map<Long, SeasonRow> season = isSeason ? guilds.seasonRows(c.getSeasonKey(), ids) : Collections.emptyMap();
        List<ContestStanding> out = new ArrayList<>();
        for (ContestEntry e : top) {
            ContestPrize prize = paid.get(e.getGuildId());
            SeasonRow row = season.get(e.getGuildId());
            out.add(new ContestStanding(e.getFinalPlace(), found.get(e.getGuildId()), e.getPoints(),
                    row == null ? null : row.getRankedWars(), isSeason ? GuildTier.of((int) e.getPoints()) : null,
                    prize == null ? 0 : prize.getTreasuryBlue(), prize != null && prize.getBoxReward() != null,
                    prize == null ? null : prize.getPaidAt()));
        }
        return out;
    }

    Contest find(long contestId) {
        return contests.findById(contestId).orElseThrow(() -> notFound(contestId));
    }

    static ApiException notFound(long contestId) {
        return new ApiException(HttpStatus.NOT_FOUND, "CONTEST_NOT_FOUND", "No contest " + contestId);
    }

    private static ApiException notDraft(Contest c, String what) {
        return new ApiException(HttpStatus.CONFLICT, "CONTEST_NOT_DRAFT", "The contest is " + c.getStatus() + ": " + what);
    }

    /** Locked before it is read: a plain read first would keep its old state under the lock (the engine may just close it). */
    private Contest changeable(long contestId) {
        Contest c = contests.lockById(contestId).orElseThrow(() -> notFound(contestId));
        if (!c.getStatus().isChangeable()) {
            throw new ApiException(HttpStatus.CONFLICT, "CONTEST_ENDED", "The contest is " + c.getStatus() + ": it can't change any more");
        }
        return c;
    }

    /** {"en": "...", "ko": "..."}: English is needed, Korean may be left out; 1 to 60 characters each. */
    static Map<String, String> name(JsonNode name) {
        if (!name.isObject() || !name.path("en").isTextual()) {
            throw invalid("The name is {\"en\": \"...\", \"ko\": \"...\"}, English needed");
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (Iterator<Map.Entry<String, JsonNode>> it = name.fields(); it.hasNext();) {
            Map.Entry<String, JsonNode> f = it.next();
            String text = f.getValue().isTextual() ? f.getValue().asText().trim() : "";
            if (!LANGUAGES.contains(f.getKey()) || text.isEmpty() || text.length() > NAME_LENGTH) {
                throw invalid("The name has en and ko, each 1 to " + NAME_LENGTH + " characters: " + f.getKey());
            }
            out.put(f.getKey(), text);
        }
        return out;
    }

    /** The earliest start of a points event published now: {@link ContestPoints#FRESH} ahead, up to the whole minute. */
    static Instant firstCountingStart(Instant now) {
        Instant earliest = now.plus(ContestPoints.FRESH);
        Instant minute = earliest.truncatedTo(ChronoUnit.MINUTES);
        return minute.equals(earliest) ? minute : minute.plus(1, ChronoUnit.MINUTES);
    }

    /** Inside {@link #MAX_WINDOW}, and not over. */
    private static void window(Instant startsAt, Instant endsAt, Instant now) {
        if (!endsAt.isAfter(startsAt)) {
            throw invalid("endsAt comes after startsAt");
        }
        if (Duration.between(startsAt, endsAt).compareTo(MAX_WINDOW) > 0) {
            throw invalid("The window is at most " + MAX_WINDOW.toDays() + " days");
        }
        if (!endsAt.isAfter(now)) {
            throw invalid("The window is over: endsAt " + endsAt + " has passed");
        }
    }

    private static int level(int level) {
        if (level < 1 || level > MAX_GUILD_LEVEL) {
            throw invalid("minGuildLevel: 1 to " + MAX_GUILD_LEVEL);
        }
        return level;
    }

    private static PointsRules rules(JsonNode rules) {
        try {
            return PointsRules.read(rules);
        } catch (IllegalArgumentException e) {
            throw invalid(e.getMessage());
        }
    }

    private static ContestPrizes prizes(JsonNode prizes, ContestType type) {
        try {
            return ContestPrizes.read(prizes, type);
        } catch (IllegalArgumentException e) {
            throw invalid(e.getMessage());
        }
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", message);
    }

    private ContestInfo info(Contest c) {
        return info(c, null, null);
    }

    private ContestInfo info(Contest c, Long prizeRows, Long prizesPaid) {
        return new ContestInfo(c.getId(), c.getType(), c.getSeasonKey(), engine.name(c), c.getStatus(), c.getStatPolicy(),
                c.getMinGuildLevel(), c.getMaxGuilds(), c.getRegistrationOpensAt(), c.getRegistrationClosesAt(), c.getStartsAt(),
                c.getEndsAt(), json.tree(c.getRules()), json.tree(c.getPrizes()), c.getCreatedAt(), c.getPublishedAt(), prizeRows,
                prizesPaid);
    }
}
