package io.tanio.player.wallet.application;

import io.tanio.common.data.Settings;
import io.tanio.common.error.ApiException;
import io.tanio.common.web.PageResponse;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.Wallet;
import io.tanio.player.wallet.domain.WalletReason;
import io.tanio.player.wallet.domain.WalletRepository;
import io.tanio.player.wallet.domain.WalletTxRepository;
import java.time.Clock;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Gems, their history and VIP. All other modules change gems only with {@link #change} and {@link #spend}. */
@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository wallets;
    private final WalletTxRepository history;
    private final VipTableCache vipTable;
    private final ProfileService profiles;
    private final Settings settings;
    private final Clock clock;

    // ---------------------------------------------------------------- read

    public WalletInfo info(Long accountId) {
        List<Wallet> both = wallets.findByAccountId(accountId);
        return new WalletInfo(balance(both, Currency.BLUE), balance(both, Currency.RED));
    }

    public PageResponse<WalletEntry> history(Long accountId, Long cursor, int limit) {
        List<WalletEntry> rows = history.history(accountId, cursor == null ? Long.MAX_VALUE : cursor, PageRequest.of(0, limit + 1)).stream()
                .map(WalletEntry::of)
                .collect(Collectors.toList());
        return PageResponse.of(rows, limit, WalletEntry::getId);
    }

    /** How many blue gems a player gets for one red gem. 0 = converting is switched off. */
    public int bluePerRed() {
        return settings.getInt("convert.red-to-blue");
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
    @Transactional
    public WalletInfo convert(Long accountId, long red, long expectedBlue, String requestKey) {
        profiles.lockActive(accountId);
        int rate = bluePerRed();
        if (rate == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "WALLET_CONVERT_OFF", "Converting gems is switched off at the moment");
        }
        long blue = red * rate;
        if (blue != expectedBlue) {
            throw new ApiException(HttpStatus.CONFLICT, "SHOP_PRICE_CHANGED", red + " red gems are " + blue + " blue gems now");
        }
        change(accountId, Currency.RED, -red, WalletReason.CONVERT, requestKey);
        change(accountId, Currency.BLUE, blue, WalletReason.CONVERT, requestKey);
        return info(accountId);
    }

    /**
     * Adds or takes gems and writes the history row. The caller has locked the player before.
     *
     * @param delta + or −. Taking more than the player has is refused
     * @param refId together with the reason it must be unique for the player, see {@link WalletReason}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void change(Long accountId, Currency currency, long delta, WalletReason reason, String refId) {
        Wallet wallet = wallets.findById(new Wallet.Key(accountId, currency)).orElseThrow(() -> noWallet(currency));
        if (delta < 0 && !wallet.canPay(-delta)) {
            throw new ApiException(HttpStatus.CONFLICT, "SHOP_INSUFFICIENT_FUNDS",
                    "Not enough " + currency + " gems: " + wallet.getBalance() + " of " + -delta);
        }
        history.save(wallet.change(delta, reason, refId, clock.instant()));
    }

    /**
     * The player buys something: takes the gems and gives VIP points for them.
     *
     * @param player locked by the caller
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void spend(Player player, Currency currency, long price, WalletReason reason, String refId) {
        change(player.getAccountId(), currency, -price, reason, refId);
        long points = currency == Currency.RED ? price * settings.getInt("vip.points-per-red") : price;
        player.addVipPoints(points, vipTable.get().levelAt(player.getVipPoints() + points), clock.instant());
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
