package io.tanio.player.shop.application;

import io.tanio.common.error.ApiException;
import io.tanio.common.gamedata.Reward;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.DailyExpBoxes;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.shop.domain.Catalog;
import io.tanio.player.shop.domain.Item;
import io.tanio.player.shop.domain.ItemCategory;
import io.tanio.player.shop.domain.Purchase;
import io.tanio.player.shop.domain.PurchaseRepository;
import io.tanio.player.shop.domain.ShopOffer;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The shop: what is on sale, and buying it for gems (docs/backend/economy-and-shop.md, section 4). */
@Service
@RequiredArgsConstructor
public class ShopService {

    private final CatalogCache catalog;
    private final PurchaseRepository purchases;
    private final RewardService rewards;
    private final DailyExpBoxes expBoxes;
    private final ProgressionService progression;
    private final WalletService wallets;
    private final ProfileService profiles;
    private final Clock clock;

    public CatalogInfo catalog() {
        Catalog all = catalog.get();
        return CatalogInfo.of(all, all.offersOnSale(clock.instant()));
    }

    /** What the player bought, newest first. */
    public PageResponse<PurchaseInfo> history(Long accountId, PageQuery page) {
        profiles.get(accountId); // an unknown player is a 404, not an empty list
        Catalog all = catalog.get();
        return page.answer(purchases.history(accountId, page.beforeId(), page.rows()),
                p -> PurchaseInfo.of(p, all.item(p.getItemDefId()).map(Item::getCode).orElse(null)), Purchase::getId);
    }

    /**
     * Buys one offer. The player gets everything at once, or the purchase is refused and costs nothing.
     *
     * @param expectedPrice what the player saw. If the price changed in the meantime, nothing happens
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public PurchaseResult purchase(Long accountId, Long offerId, Currency currency, long expectedPrice) {
        Player player = profiles.lockActive(accountId);
        Instant now = clock.instant();
        Catalog all = catalog.get();
        ShopOffer offer = all.offerOnSale(offerId, now).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "SHOP_OFFER_NOT_FOUND", "This offer isn't on sale"));
        Item item = all.item(offer.getItemDefId()).orElseThrow(IllegalStateException::new);
        Reward contents = item.asReward(offer.getQuantity());

        if (player.getLevel() < item.getRequiredLevel()) {
            throw refused("SHOP_LEVEL_TOO_LOW", item.getCode() + " needs player level " + item.getRequiredLevel());
        }
        Integer limit = offer.getLimitPerAccount();
        if (limit != null && purchases.countByAccountIdAndOfferId(accountId, offerId) >= limit) {
            throw refused("SHOP_LIMIT_REACHED", "This offer can be bought only " + limit + " times");
        }
        rewards.check(player, contents);
        int boxes = contents.getItems().stream() // also the exp boxes inside a package count for the daily limit
                .filter(it -> all.find(it.getCode()).filter(i -> i.getCategory() == ItemCategory.EXP_BOX).isPresent())
                .mapToInt(Reward.Item::getQty).sum();
        if (boxes > 0) {
            expBoxes.buy(player, boxes);
        }
        Long price = offer.priceIn(currency);
        if (price == null) {
            throw refused("SHOP_WRONG_CURRENCY", "This offer isn't sold for " + currency + " gems");
        }
        if (price != expectedPrice) {
            throw refused("SHOP_PRICE_CHANGED", "The price is " + price + " " + currency + " now");
        }

        Purchase purchase = purchases.save(Purchase.of(accountId, offer, currency, now));
        String refId = purchase.getId().toString();
        wallets.spend(player, currency, price, WalletReason.PURCHASE, refId);
        Received received = rewards.give(player, contents, WalletReason.PURCHASE, refId);
        return new PurchaseResult(purchase.getId(), received, wallets.info(player), player.getVipLevel(), progression.level(player));
    }

    private static ApiException refused(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
