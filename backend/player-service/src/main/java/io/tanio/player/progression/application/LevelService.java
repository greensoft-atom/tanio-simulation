package io.tanio.player.progression.application;

import io.tanio.common.gamedata.Reward;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.domain.LevelTable;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Exp and level-ups (docs/backend/progression.md, section 3). All other modules give exp only with {@link #addExp}. */
@Service
@RequiredArgsConstructor
public class LevelService {

    private final LevelTableCache levelTable;
    private final ProfileService profiles;
    private final WalletService wallets;
    private final Clock clock;

    /**
     * Adds exp, raises the level and gives the gems of every level that was reached.
     *
     * @param player locked by the caller
     * @param exp    above 0
     * @return the gems of all new levels together
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Reward addExp(Player player, long exp) {
        profiles.checkLocked(player);
        LevelTable table = levelTable.get();
        int before = player.getLevel();
        LevelTable.Position after = table.advance(before, player.getExp(), exp);
        player.addExp(exp, after.getLevel(), after.getExp(), clock.instant());

        long blue = 0;
        long red = 0;
        for (int level = before + 1; level <= after.getLevel(); level++) {
            Reward gift = table.giftAt(level);
            blue += give(player, Currency.BLUE, gift.getBlue(), level);
            red += give(player, Currency.RED, gift.getRed(), level);
        }
        return Reward.gems(blue, red);
    }

    private long give(Player player, Currency currency, long gems, int level) {
        if (gems > 0) {
            wallets.change(player, currency, gems, WalletReason.LEVEL_REWARD, String.valueOf(level));
        }
        return gems;
    }
}
