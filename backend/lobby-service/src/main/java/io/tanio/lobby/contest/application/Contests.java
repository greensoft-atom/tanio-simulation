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
import io.tanio.lobby.guild.application.GuildBadge;
import io.tanio.lobby.guild.application.GuildsForContests;
import io.tanio.lobby.guild.application.GuildsForContests.SeasonRow;
import io.tanio.lobby.guild.domain.GuildTier;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * The contests for the admin (administration.md §4.5, D184): the list, one contest, its standings, a new name or new prizes, and the
 * cancel. The engine ({@link ContestEngine}) does the rest; both lock the contest row, so a change and a close never cross.
 */
@Service
@RequiredArgsConstructor
public class Contests {

    /** The standings show the first places only; the details count all prize rows. */
    public static final int STANDINGS = 100;
    static final int NAME_LENGTH = 60;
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
     * A new name or new prizes (null keeps it) of a contest that hasn't ended: from its close on, its prize rows are written. The
     * prizes are checked by the rules of its type and saved in their normal form.
     *
     * @return the contest as it was before
     * @throws ApiException CONTEST_NOT_FOUND, CONTEST_ENDED, VALIDATION_FAILED
     */
    public ContestInfo change(long contestId, JsonNode name, JsonNode newPrizes) {
        if (name == null && newPrizes == null) {
            throw invalid("Give a name, prizes or both");
        }
        String nameText = name == null ? null : json.write(name(name));
        return transactions.run(() -> {
            Contest c = changeable(contestId);
            ContestInfo before = info(c);
            String prizesText = newPrizes == null ? null : prizes(newPrizes, c.getType()).toJson().toString();
            c.changed(nameText, prizesText);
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
     * The first {@link #STANDINGS} places. A running season: the order now and the prize each place would get; from the close: the
     * places as written, with the prize and when it was paid. Other contests: nothing yet (steps 5e and 5f).
     *
     * @throws ApiException CONTEST_NOT_FOUND
     */
    public List<ContestStanding> standings(long contestId) {
        return transactions.run(() -> {
            Contest c = find(contestId);
            if (c.getType() != ContestType.SEASON) {
                return new ArrayList<ContestStanding>();
            }
            if (c.getStatus() == ContestStatus.RUNNING) {
                return seasonStandings(c, guilds.seasonOrder(c.getSeasonKey(), settings.seasonMinWars(), STANDINGS));
            }
            if (c.getStatus() == ContestStatus.CLOSING || c.getStatus() == ContestStatus.FINISHED) {
                return placed(c);
            }
            return new ArrayList<ContestStanding>();
        });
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
        Map<Long, SeasonRow> season = guilds.seasonRows(c.getSeasonKey(), ids);
        List<ContestStanding> out = new ArrayList<>();
        for (ContestEntry e : top) {
            ContestPrize prize = paid.get(e.getGuildId());
            SeasonRow row = season.get(e.getGuildId());
            out.add(new ContestStanding(e.getFinalPlace(), found.get(e.getGuildId()), e.getPoints(),
                    row == null ? null : row.getRankedWars(), GuildTier.of((int) e.getPoints()),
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
