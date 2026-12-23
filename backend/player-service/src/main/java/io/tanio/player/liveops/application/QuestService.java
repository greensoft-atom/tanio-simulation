package io.tanio.player.liveops.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Settings;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.ResultRecorded;
import io.tanio.common.gamedata.Reward;
import io.tanio.game.data.Mode;
import io.tanio.player.liveops.domain.PlayerLoginCalendar;
import io.tanio.player.liveops.domain.PlayerQuest;
import io.tanio.player.liveops.domain.PlayerQuestRepository;
import io.tanio.player.liveops.domain.QuestObjective;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.shop.application.Received;
import io.tanio.player.shop.application.RewardService;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.WalletReason;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quests of players (liveops.md §2, D160): the daily set, written at the first contact of a game day; progress only from results of
 * the server; claims. Everything runs under the player lock, so a set is written once and a quest pays once.
 */
@Service
public class QuestService {

    private final QuestDefs defs;
    private final PlayerQuestRepository rows;
    private final LoginCalendarService calendars;
    private final ProfileService profiles;
    private final RewardService rewards;
    private final WalletService wallets;
    private final ProgressionService progression;
    private final Transactions transactions;
    private final GameDay gameDay;
    private final Clock clock;
    private final IntSupplier dailyCount;

    public QuestService(QuestDefs defs, PlayerQuestRepository rows, LoginCalendarService calendars, ProfileService profiles,
            RewardService rewards, WalletService wallets, ProgressionService progression, Transactions transactions, GameDay gameDay,
            Clock clock, Settings settings) {
        this.defs = defs;
        this.rows = rows;
        this.calendars = calendars;
        this.profiles = profiles;
        this.rewards = rewards;
        this.wallets = wallets;
        this.progression = progression;
        this.transactions = transactions;
        this.gameDay = gameDay;
        this.clock = clock;
        this.dailyCount = settings.number(QuestCountCheck.NAME);
    }

    // ---------------------------------------------------------------- players

    /** Today's set (made if it is missing) and the open overall quests. Counts today as a login day. */
    public QuestsInfo list(Long accountId, String language) {
        return transactions.run(() -> {
            Player player = profiles.lockActive(accountId);
            Instant now = clock.instant();
            LocalDate today = gameDay.of(now);
            Mine mine = prepare(player, today, now);
            int vipPct = wallets.vipDailyRewardPct(player);
            List<QuestView> daily = defs.of(mine.daily.keySet()).stream()
                    .map(quest -> QuestView.of(quest, mine.daily.get(quest.id()), language, shownReward(quest, vipPct)))
                    .collect(Collectors.toList());
            List<QuestView> overall = defs.all().stream()
                    .filter(quest -> isOpen(quest, mine, player) && !isClaimed(mine.overall.get(quest.id())))
                    .map(quest -> QuestView.of(quest, mine.overall.get(quest.id()), language, quest.getReward()))
                    .collect(Collectors.toList());
            return new QuestsInfo(today, gameDay.start(today.plusDays(1)), daily, overall);
        });
    }

    /**
     * A quest of today's set, or an open overall quest, that is completed. An unclaimed daily quest is gone with its game day. The
     * controller runs it once per Idempotency-Key, so a repeat after a lost answer gets the first answer.
     */
    public QuestClaimResult claim(Long accountId, Long questId) {
        return transactions.run(() -> {
            Player player = profiles.lockActive(accountId);
            Instant now = clock.instant();
            Mine mine = prepare(player, gameDay.of(now), now);
            Quest quest = defs.get(questId);
            PlayerQuest row = quest == null ? null : quest.getDef().isDaily() ? mine.daily.get(questId) : mine.overall.get(questId);
            if (quest == null || quest.getDef().isDaily() && row == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "QUEST_NOT_FOUND", "This quest isn't one of today's quests");
            }
            if (isClaimed(row)) {
                throw refused("QUEST_CLAIMED", "This quest was claimed already");
            }
            if (!quest.getDef().isDaily() && !isOpen(quest, mine, player)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "QUEST_NOT_FOUND", "This quest isn't open");
            }
            if (row == null || !row.isCompleted()) {
                throw refused("QUEST_NOT_DONE", "This quest isn't completed yet");
            }
            row.claim(now);
            Received received = rewards.give(player, shownReward(quest, wallets.vipDailyRewardPct(player)), WalletReason.QUEST, row.ref());
            return new QuestClaimResult(questId, received, wallets.info(player), progression.level(player));
        });
    }

    // ---------------------------------------------------------------- results

    /**
     * The progress of one life, in the transaction of ResultRecorded that gives its exp and gems: so the event inbox keeps it from
     * counting twice. The caller has checked that the life still pays (BattleRewards). It counts for the game day on which it ended:
     * for today the set is made if it is missing, for an earlier day only existing rows change. An overall quest of a chain counts
     * from the result after the one that completed its predecessor.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Long accountId, ResultRecorded life) {
        Player player = profiles.lock(accountId);
        Instant now = clock.instant();
        LocalDate today = gameDay.of(now);
        LocalDate day = gameDay.of(life.getEndedAt());
        if (day.isAfter(today)) {
            day = today; // the clock of a game-server a moment ahead
        }
        Mine mine = load(player, day);
        if (day.equals(today)) {
            makeDailySet(player, day, mine);
        }
        for (PlayerQuest row : mine.daily.values()) {
            Quest quest = defs.get(row.getQuestId());
            if (quest != null && quest.getDef().countsIn(life.getMode())) {
                count(quest, row, life, now);
            }
        }
        List<Quest> open = defs.all().stream().filter(quest -> isOpen(quest, mine, player) && quest.getDef().countsIn(life.getMode()))
                .collect(Collectors.toList());
        for (Quest quest : open) {
            PlayerQuest row = mine.overall.get(quest.id());
            if (row == null) {
                row = PlayerQuest.overall(player.getAccountId(), quest.id());
                if (count(quest, row, life, now)) {
                    rows.save(row);
                }
            } else {
                count(quest, row, life, now);
            }
        }
    }

    /** @return true if the progress changed */
    private static boolean count(Quest quest, PlayerQuest row, ResultRecorded life, Instant now) {
        QuestObjective objective = quest.getDef().getObjective();
        long amount = amount(objective, life);
        return objective.counts() == QuestObjective.Counts.HIGHEST ? row.reach(amount, quest.getDef().goal(), now)
                : row.add(amount, quest.getDef().goal(), now);
    }

    /** What the life gives to a quest with this objective. */
    static long amount(QuestObjective objective, ResultRecorded life) {
        switch (objective) {
            case KILL_PLAYERS:
                return (long) Math.max(0, life.getKills()) + Math.max(0, life.getBotKills());
            case DESTROY_SHAPES:
                return Math.max(0, life.getShapes());
            case PLAY_MINUTES:
                return Math.max(0, life.getActiveSeconds());
            case EARN_SCORE:
                return Math.max(0, life.getEarned());
            case COLLECT_GEMS:
                return Math.max(0, life.getGems());
            case USE_EQUIPMENT:
                return life.getItemsUsed() == null ? 0 : life.getItemsUsed().values().stream().mapToLong(uses -> Math.max(0, uses)).sum();
            case REACH_BATTLE_LEVEL:
                return startsHigh(life.getMode()) ? 0 : Math.max(0, life.getMaxLevel());
            case PLAY_MATCHES:
                return life.qualifiedMatch() ? 1 : 0;
            case WIN_MATCHES:
                return life.qualifiedWin() ? 1 : 0;
            default:
                return 0;
        }
    }

    /** A guild mode starts every life at a high level (15, D174): a level there was no climb. */
    private static boolean startsHigh(String mode) {
        Mode m = Mode.ofName(mode);
        return m != null && m.isClosed();
    }

    // ---------------------------------------------------------------- the rows of a player

    /** The rows of a game day and the overall rows, by quest id. */
    static final class Mine {
        final Map<Long, PlayerQuest> daily = new HashMap<>();
        final Map<Long, PlayerQuest> overall = new HashMap<>();
    }

    Mine load(Player player, LocalDate day) {
        Mine mine = new Mine();
        for (PlayerQuest row : rows.findByAccountIdAndPeriodKeyIn(player.getAccountId(), Arrays.asList(day.toString(), PlayerQuest.OVERALL))) {
            (PlayerQuest.OVERALL.equals(row.getPeriodKey()) ? mine.overall : mine.daily).put(row.getQuestId(), row);
        }
        return mine;
    }

    /**
     * For a read or a claim: today's set, today as a login day, and the overall quests of the player's state (level, login days), so a
     * level from a box or a day without a battle counts at once.
     */
    private Mine prepare(Player player, LocalDate today, Instant now) {
        PlayerLoginCalendar calendar = calendars.of(player.getAccountId());
        calendar.cameOn(today);
        Mine mine = load(player, today);
        makeDailySet(player, today, mine);
        setStates(player, calendar, mine, now);
        return mine;
    }

    /** At the first contact of a game day: the set of the day, written together, so it stays the same for the whole day. */
    private void makeDailySet(Player player, LocalDate day, Mine mine) {
        if (!mine.daily.isEmpty()) {
            return;
        }
        List<Quest> pool = defs.dailyPool(player.getLevel());
        int count = Math.max(0, dailyCount.getAsInt()) + wallets.vipExtraDailyQuests(player);
        for (Quest quest : QuestDraw.draw(pool, count, ThreadLocalRandom.current())) {
            mine.daily.put(quest.id(), rows.save(PlayerQuest.daily(player.getAccountId(), day, quest.id())));
        }
    }

    /** Until nothing changes, because a completed quest can open the next one of its chain. */
    private void setStates(Player player, PlayerLoginCalendar calendar, Mine mine, Instant now) {
        boolean completedOne;
        do {
            completedOne = false;
            List<Quest> open = new ArrayList<>();
            for (Quest quest : defs.all()) {
                if (quest.getDef().getObjective().counts() == QuestObjective.Counts.STATE && isOpen(quest, mine, player)) {
                    open.add(quest);
                }
            }
            for (Quest quest : open) {
                long value = quest.getDef().getObjective() == QuestObjective.LOGIN_DAYS ? calendar.getLoginDays() : player.getLevel();
                PlayerQuest row = mine.overall.get(quest.id());
                boolean isNew = row == null;
                if (isNew) {
                    row = PlayerQuest.overall(player.getAccountId(), quest.id());
                }
                if (row.reach(value, quest.getDef().goal(), now)) {
                    if (isNew) {
                        mine.overall.put(quest.id(), rows.save(row));
                    }
                    completedOne |= row.isCompleted();
                }
            }
        } while (completedOne);
    }

    /** An enabled overall quest for the player's level whose predecessor is completed. */
    private static boolean isOpen(Quest quest, Mine mine, Player player) {
        if (quest.getDef().isDaily() || !quest.getDef().getEnabled() || !quest.getDef().isFor(player.getLevel())) {
            return false;
        }
        Long prev = quest.getDef().getPrevQuestId();
        return prev == null || mine.overall.containsKey(prev) && mine.overall.get(prev).isCompleted();
    }

    private static boolean isClaimed(PlayerQuest row) {
        return row != null && row.isClaimed();
    }

    /** Daily quests get the VIP bonus on gems, like the daily gift (economy-and-shop.md §7). */
    private static Reward shownReward(Quest quest, int vipPct) {
        return quest.getDef().isDaily() ? quest.getReward().withMoreGems(vipPct) : quest.getReward();
    }

    private static ApiException refused(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
