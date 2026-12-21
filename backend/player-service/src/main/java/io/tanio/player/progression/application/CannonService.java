package io.tanio.player.progression.application;

import io.tanio.common.error.ApiException;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.domain.FeatureRule;
import io.tanio.player.progression.domain.FeatureTable;
import io.tanio.player.progression.domain.PlayerFeature;
import io.tanio.player.progression.domain.PlayerFeatureRepository;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The 8 cannon features: permanent bonuses that the player buys with a feature point and gems (progression.md, section 4). */
@Service
@RequiredArgsConstructor
public class CannonService {

    private final ProfileService profiles;
    private final ProgressionService progression;
    private final WalletService wallets;
    private final PlayerFeatureRepository features;
    private final FeatureTableCache featureTable;

    public CannonInfo info(Long accountId) {
        return info(profiles.get(accountId));
    }

    /**
     * Raises one feature by one level.
     *
     * @param expectedPrice what the player saw. If the price changed in the meantime, nothing happens
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public UpgradeResult upgrade(Long accountId, int feature, Currency currency, long expectedPrice) {
        Player player = profiles.lockActive(accountId);
        FeatureTable table = featureTable.get();
        if (!table.hasFeature(feature)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FEATURE_NOT_FOUND", "The features are 0-7");
        }
        PlayerFeature current = features.findById(new PlayerFeature.Key(accountId, feature))
                .orElseGet(() -> PlayerFeature.level0(accountId, feature));
        int next = current.getLevel() + 1;
        FeatureRule rule = table.rule(feature, next).orElseThrow(() -> refused("FEATURE_MAX_LEVEL", "This feature has the highest level"));

        ProgressionInfo own = progression.info(player);
        if (own.getGrade() < rule.getRequiredGrade()) {
            throw refused("FEATURE_GRADE_TOO_LOW", "Level " + next + " opens at grade " + rule.getRequiredGrade());
        }
        if (own.getFreeFeaturePoints() < 1) {
            throw refused("FEATURE_NO_POINT", "No free feature point. The next one comes with a new player level");
        }
        long price = currency == Currency.BLUE ? rule.getPriceBlue() : rule.getPriceRed();
        if (price != expectedPrice) {
            throw refused("SHOP_PRICE_CHANGED", "The price is " + price + " " + currency + " now");
        }

        wallets.spend(player, currency, price, WalletReason.FEATURE_UPGRADE, feature + ":" + next);
        current.levelUp();
        features.save(current);
        return new UpgradeResult(info(player), wallets.info(player), player.getVipLevel());
    }

    private CannonInfo info(Player player) {
        ProgressionInfo own = progression.info(player);
        return new CannonInfo(own.getCannonLevel(), own.getCannonStars(), own.getGrade(), own.getFreeFeaturePoints(), features(player));
    }

    /** Always 8, in the order of the feature number. */
    public List<FeatureInfo> features(Player player) {
        FeatureTable table = featureTable.get();
        Map<Integer, Integer> levels = features.findByAccountId(player.getAccountId()).stream()
                .collect(Collectors.toMap(PlayerFeature::getFeature, PlayerFeature::getLevel));
        return IntStream.range(0, FeatureTable.FEATURES)
                .mapToObj(f -> {
                    int level = levels.getOrDefault(f, 0);
                    return new FeatureInfo(f, level, table.bonusPct(f, level),
                            table.rule(f, level + 1).map(FeatureInfo.NextLevel::of).orElse(null));
                })
                .collect(Collectors.toList());
    }

    private static ApiException refused(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
