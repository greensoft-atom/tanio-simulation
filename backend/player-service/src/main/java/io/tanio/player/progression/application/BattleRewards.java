package io.tanio.player.progression.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Settings;
import io.tanio.common.events.ResultRecorded;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.domain.PlayerDaily;
import io.tanio.player.progression.domain.PlayerDailyRepository;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import java.time.Clock;
import java.time.Duration;
import java.util.function.IntSupplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * What a life in the arena gives (ranking.md §7, D117): player exp from the exp of the battle and the active minutes (and the win
 * bonus of a match, D171), and blue gems for the arena gems, up to the daily limit of the game day on which the life ended. Called once per life by the handler of
 * ResultRecorded; the event inbox and the unique key of the ledger keep a life from paying twice.
 *
 * <p>The inbox remembers a handled event for 14 days (tanio.purge.rules.inbox). ranking-service takes lives of up to 35 days, so a
 * life that ended more than {@link #MAX_AGE} ago gives nothing: if its event came a second time, nothing would show that it was paid.
 */
@Slf4j
@Service
public class BattleRewards {

    /** shorter than the 14 days of the inbox, by a day for the clocks of the game-servers */
    public static final Duration MAX_AGE = Duration.ofDays(13);

    private final ProfileService profiles;
    private final LevelService levels;
    private final WalletService wallets;
    private final PlayerDailyRepository days;
    private final GameDay gameDay;
    private final Clock clock;
    private final IntSupplier scorePerExp;
    private final IntSupplier expPerMinute;
    private final IntSupplier expCap;
    private final IntSupplier bluePerGem;
    private final IntSupplier dailyCapBlue;
    private final IntSupplier winBonusExp;

    public BattleRewards(ProfileService profiles, LevelService levels, WalletService wallets, PlayerDailyRepository days, GameDay gameDay,
            Clock clock, Settings settings) {
        this.profiles = profiles;
        this.levels = levels;
        this.wallets = wallets;
        this.days = days;
        this.gameDay = gameDay;
        this.clock = clock;
        this.scorePerExp = settings.number("battle.score-per-exp");
        this.expPerMinute = settings.number("battle.exp-per-minute");
        this.expCap = settings.number("battle.exp-cap");
        this.bluePerGem = settings.number("pickup.blue-per-gem");
        this.dailyCapBlue = settings.number("pickup.daily-cap-blue");
        this.winBonusExp = settings.number("battle.win-bonus-exp");
    }

    /**
     * Locks the player and gives exp (with its level gifts) and gems. A banned or deleted account gets nothing, and neither does a
     * life older than {@link #MAX_AGE}.
     *
     * @param lifeId the reference of the gems in the ledger
     * @return false if the life gives nothing, so it counts for no quest either
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean give(Long accountId, String lifeId, ResultRecorded life) {
        if (life.getEndedAt().isBefore(clock.instant().minus(MAX_AGE))) {
            log.warn("Life {} of account {} ended at {}: no reward, it is older than {} days", lifeId, accountId, life.getEndedAt(),
                    MAX_AGE.toDays());
            return false;
        }
        Player player = profiles.lock(accountId);
        if (!player.isActive()) {
            log.info("Life {} of account {}: no reward, the account is {}", lifeId, accountId, player.getStatus());
            return false;
        }
        long exp = exp(life) + winBonus(life);
        if (exp > 0) {
            levels.addExp(player, exp);
        }
        long blue = arenaGems(player, lifeId, life);
        log.debug("Life {} of account {}: {} exp, {} blue", lifeId, accountId, exp, blue);
        return true;
    }

    /** min(cap, floor(earned / score-per-exp) + exp-per-minute × floor(active seconds / 60)). */
    long exp(ResultRecorded life) {
        int perExp = scorePerExp.getAsInt();
        long fromBattle = perExp <= 0 ? 0 : Math.max(0, life.getEarned()) / perExp;
        long fromTime = (long) Math.max(0, expPerMinute.getAsInt()) * (Math.max(0, life.getActiveSeconds()) / 60);
        return Math.min(Math.max(0, expCap.getAsInt()), fromBattle + fromTime);
    }

    /** battle.win-bonus-exp (100) for the final life of a qualified match that the player's team won (D171), beside the cap. */
    long winBonus(ResultRecorded life) {
        return life.qualifiedWin() ? Math.max(0, winBonusExp.getAsInt()) : 0;
    }

    /** The gems' worth, at most what is left of the daily limit on the game day of the life's end. */
    private long arenaGems(Player player, String lifeId, ResultRecorded life) {
        long worth = (long) Math.max(0, life.getGems()) * Math.max(0, bluePerGem.getAsInt());
        if (worth == 0) {
            return 0;
        }
        PlayerDaily.Key key = new PlayerDaily.Key(player.getAccountId(), gameDay.of(life.getEndedAt()));
        PlayerDaily day = days.findById(key).orElseGet(() -> PlayerDaily.start(key.getAccountId(), key.getGameDay()));
        long blue = Math.min(worth, Math.max(0, dailyCapBlue.getAsInt() - day.getPickupBlue()));
        if (blue == 0) {
            return 0;
        }
        day.addPickupBlue((int) blue);
        days.save(day);
        wallets.change(player, Currency.BLUE, blue, WalletReason.MATCH_PICKUP, lifeId);
        return blue;
    }
}
