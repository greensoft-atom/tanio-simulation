package io.tanio.player.me.application;

import io.tanio.common.data.Settings;
import io.tanio.common.error.ApiException;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.CannonService;
import io.tanio.player.progression.application.FeatureInfo;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.progression.application.TankClassService;
import io.tanio.player.shop.application.LoadoutService;
import io.tanio.player.wallet.application.WalletService;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** The battle profile (lobby.md §4.2, progression.md §4.2): collected from the modules below for every ticket. */
@Service
public class BattleProfileService {

    private final PlayerCreator creator;
    private final ProfileService profiles;
    private final ProgressionService progression;
    private final CannonService cannons;
    private final TankClassService tankClasses;
    private final WalletService wallets;
    private final LoadoutService loadouts;
    private final IntSupplier bonusCapPct;

    BattleProfileService(PlayerCreator creator, ProfileService profiles, ProgressionService progression, CannonService cannons,
            TankClassService tankClasses, WalletService wallets, LoadoutService loadouts, Settings settings) {
        this.creator = creator;
        this.profiles = profiles;
        this.progression = progression;
        this.cannons = cannons;
        this.tankClasses = tankClasses;
        this.wallets = wallets;
        this.loadouts = loadouts;
        this.bonusCapPct = settings.number("bonus.cap-pct");
    }

    /** Creates the player if this is the first game of the account. A banned or deleted account can't play. */
    public BattleProfile get(Long accountId) {
        Player player = profiles.find(accountId).orElseGet(() -> {
            creator.createIfMissing(accountId);
            return profiles.get(accountId);
        });
        if (!player.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_BANNED", player.isDeleted() ? "This account is deleted" : "This account is banned");
        }
        int vip = wallets.vipStatBonusPct(player);
        int cap = bonusCapPct.getAsInt();
        List<Double> bonus = new ArrayList<>();
        for (FeatureInfo feature : cannons.features(player)) {
            bonus.add((double) Math.min(cap, feature.getBonusPct() + vip));
        }
        return new BattleProfile(accountId, player.getNickname(), player.getTag(), player.getLevel(), player.getVipLevel(),
                progression.info(player).getCannonStars(), bonus, tankClasses.info(player).getUnlocked(), loadouts.lookCodes(player),
                player.getProfileVersion(), loadouts.battleEquipment(player));
    }
}
