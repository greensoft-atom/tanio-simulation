package io.tanio.player.wallet.application;

import io.tanio.common.data.Settings;
import io.tanio.common.error.ApiException;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.Wallet;
import io.tanio.player.wallet.domain.WalletReason;
import io.tanio.player.wallet.domain.WalletRepository;
import io.tanio.player.wallet.domain.WalletTx;
import io.tanio.player.wallet.domain.WalletTxRepository;
import java.time.Clock;
import java.util.List;
import java.util.function.IntSupplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Gems, their history and VIP. All other modules change gems only with {@link #change} and {@link #spend}. */
@Service
public class WalletService {

    private final WalletRepository wallets;
    private final WalletTxRepository history;
    private final VipTableCache vipTable;
    private final ProfileService profiles;
    private final Clock clock;
    private final IntSupplier bluePerRed;
    private final IntSupplier vipPointsPerRed;

    public WalletService(WalletRepository wallets, WalletTxRepository history, VipTableCache vipTable, ProfileService profiles,
            Settings settings, Clock clock) {
        this.wallets = wallets;
        this.history = history;
        this.vipTable = vipTable;
        this.profiles = profiles;
        this.clock = clock;
        this.bluePerRed = settings.number("convert.red-to-blue");
        this.vipPointsPerRed = settings.number("vip.points-per-red");
    }

    // ---------------------------------------------------------------- read

    /** The VIP bonus on every stat in battle, in percent. */
    public int vipStatBonusPct(Player player) {
        return vipTable.get().statBonusPct(player.getVipLevel());
    }

    /** The VIP bonus on the gems of daily gifts and daily quests, in percent. */
    public int vipDailyRewardPct(Player player) {
        return vipTable.get().dailyRewardPct(player.getVipLevel());
    }

    /** Daily quests on top of the normal number, for the VIP level. */
    public int vipExtraDailyQuests(Player player) {
        return vipTable.get().extraDailyQuests(player.getVipLevel());
    }

    public WalletInfo info(Long accountId) {
        return info(profiles.get(accountId));
    }

    public WalletInfo info(Player player) {
        List<Wallet> both = wallets.findByAccountId(player.getAccountId());
        return new WalletInfo(balance(both, Currency.BLUE), balance(both, Currency.RED));
    }

    public PageResponse<WalletEntry> history(Long accountId, PageQuery page) {
        profiles.get(accountId); // an unknown player is a 404, not an empty list
        return page.answer(history.history(accountId, page.beforeId(), page.rows()), WalletEntry::of, WalletTx::getId);
    }

    /** How many blue gems a player gets for one red gem. 0 = converting is switched off. */
    public int bluePerRed() {
        return bluePerRed.getAsInt();
    }

    // ---------------------------------------------------------------- change

    /** Two empty wallets, blue and red. Part of the transaction that creates a player. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void open(Long accountId) {
        for (Currency currency : Currency.values()) {
            wallets.save(Wallet.empty(accountId, currency));
        }
    }

    /**
     * Turns red gems into blue ones. The other way round isn't possible.
     *
     * @param expectedBlue what the player saw. If an admin changed the rate in the meantime, nothing happens
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public WalletInfo convert(Long accountId, long red, long expectedBlue, String requestKey) {
        Player player = profiles.lockActive(accountId);
        int rate = bluePerRed();
        if (rate == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "WALLET_CONVERT_OFF", "Converting gems is switched off at the moment");
        }
        long blue = red * rate;
        if (blue != expectedBlue) {
            throw new ApiException(HttpStatus.CONFLICT, "SHOP_PRICE_CHANGED", red + " red gems are " + blue + " blue gems now");
        }
        change(player, Currency.RED, -red, WalletReason.CONVERT, requestKey);
        change(player, Currency.BLUE, blue, WalletReason.CONVERT, requestKey);
        return info(player);
    }

    /**
     * Adds or takes gems and writes the history row.
     *
     * @param player locked by the caller
     * @param delta  + or −. Taking more than the player has is refused
     * @param refId  together with the reason it must be unique for the player, see {@link WalletReason}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void change(Player player, Currency currency, long delta, WalletReason reason, String refId) {
        Wallet wallet = lockedWallet(player, currency);
        if (delta < 0 && !wallet.canPay(-delta)) {
            throw new ApiException(HttpStatus.CONFLICT, "SHOP_INSUFFICIENT_FUNDS",
                    "Not enough " + currency + " gems: " + wallet.getBalance() + " of " + -delta);
        }
        history.save(wallet.change(delta, reason, refId, clock.instant()));
    }

    /**
     * Takes gems back after the real money went back (a refund), also if the player has spent them already. That's the only
     * case in which a balance goes below 0; then the player can't buy anything until it's 0 or more again.
     *
     * @param player locked by the caller
     * @param gems   above 0
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void takeBack(Player player, Currency currency, long gems, WalletReason reason, String refId) {
        history.save(lockedWallet(player, currency).change(-gems, reason, refId, clock.instant()));
    }

    /** @return true if the player has a history row with this reason and reference, for example a guild fee that was paid */
    public boolean booked(Long accountId, WalletReason reason, String refId) {
        return history.existsByAccountIdAndReasonAndRefId(accountId, reason, refId);
    }

    /**
     * The player buys something: takes the gems and gives VIP points for them.
     *
     * @param player locked by the caller
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void spend(Player player, Currency currency, long price, WalletReason reason, String refId) {
        change(player, currency, -price, reason, refId);
        long points = currency == Currency.RED ? price * vipPointsPerRed.getAsInt() : price;
        player.addVipPoints(points, vipTable.get().levelAt(player.getVipPoints() + points), clock.instant());
    }

    private Wallet lockedWallet(Player player, Currency currency) {
        profiles.checkLocked(player);
        return wallets.findById(new Wallet.Key(player.getAccountId(), currency)).orElseThrow(() -> noWallet(currency));
    }

    private static long balance(List<Wallet> wallets, Currency currency) {
        return wallets.stream()
                .filter(w -> w.getCurrency() == currency)
                .findFirst()
                .orElseThrow(() -> noWallet(currency))
                .getBalance();
    }

    private static IllegalStateException noWallet(Currency currency) {
        return new IllegalStateException("A player has no " + currency + " wallet");
    }
}
