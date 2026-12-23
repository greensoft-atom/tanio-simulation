package io.tanio.player.admin.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.gamedata.Reward;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.liveops.application.BoxInfo;
import io.tanio.player.liveops.application.QuestDefService;
import io.tanio.player.liveops.application.QuestsInfo;
import io.tanio.player.liveops.application.RewardBoxService;
import io.tanio.player.profile.application.NameService;
import io.tanio.player.profile.application.PlayerInfo;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.CannonService;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.progression.application.TankClassService;
import io.tanio.player.shop.application.BattleUseInfo;
import io.tanio.player.shop.application.BattleUses;
import io.tanio.player.shop.application.InventoryService;
import io.tanio.player.shop.application.LoadoutService;
import io.tanio.player.shop.application.PurchaseInfo;
import io.tanio.player.shop.application.RewardService;
import io.tanio.player.shop.application.ShopService;
import io.tanio.player.wallet.application.WalletEntry;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** What an admin can do with players. Every change and its row in the admin history are one transaction. */
@Service
@RequiredArgsConstructor
public class AdminPlayerService {

    private final ProfileService profiles;
    private final ProgressionService progression;
    private final CannonService cannons;
    private final WalletService wallets;
    private final TankClassService tankClasses;
    private final InventoryService inventory;
    private final RewardService rewards;
    private final ShopService shop;
    private final BattleUses battleUses;
    private final LoadoutService loadouts;
    private final NameService names;
    private final AdminAudit audit;
    private final Transactions transactions;
    private final RewardBoxService boxes;
    private final QuestDefService quests;
    private final Clock clock;

    public PageResponse<PlayerInfo> search(String name, PageQuery page) {
        return profiles.search(name, page);
    }

    public PlayerDetails details(Long accountId) {
        return details(profiles.get(accountId));
    }

    public PageResponse<WalletEntry> walletHistory(Long accountId, PageQuery page) {
        return wallets.history(accountId, page);
    }

    public PageResponse<PurchaseInfo> purchases(Long accountId, PageQuery page) {
        return shop.history(accountId, page);
    }

    public PageResponse<BattleUseInfo> battleUses(Long accountId, PageQuery page) {
        return battleUses.history(accountId, page);
    }

    /**
     * Gives or takes gems, also for a banned player. The history row of the gems has the id of the row in the admin history.
     *
     * @param amount + or −. The balance can't go below 0
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public PlayerDetails changeGems(AdminCall by, Long accountId, Currency currency, long amount) {
        Player player = profiles.lock(accountId);
        long auditId = audit.write(by, "GEMS_CHANGE", "ACCOUNT", accountId,
                "currency", currency, "amount", amount, "before", wallets.info(player));
        wallets.change(player, currency, amount, WalletReason.ADMIN, String.valueOf(auditId));
        return details(player);
    }

    /**
     * Gives or takes items, also for a banned player.
     *
     * @param quantity + or −. Not more can be taken than the player has
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public PlayerDetails changeItems(AdminCall by, Long accountId, Long itemId, int quantity) {
        Player player = profiles.lock(accountId);
        long auditId = audit.write(by, "ITEMS_CHANGE", "ACCOUNT", accountId,
                "itemId", itemId, "quantity", quantity, "before", inventory.owned(player, itemId));
        if (quantity > 0) {
            rewards.giveItem(player, itemId, quantity, String.valueOf(auditId));
        } else {
            rewards.takeItem(player, itemId, -quantity);
        }
        return details(player);
    }

    /** @param day a game day, null = today */
    public QuestsInfo quests(Long accountId, LocalDate day) {
        return quests.ofPlayer(accountId, day);
    }

    public PageResponse<BoxInfo> boxes(Long accountId, PageQuery page) {
        return boxes.history(accountId, page);
    }

    /** A gift box (D159), also for a banned player: it can claim it when it is back. The box's ref is the row in the admin history. */
    @Transactional(propagation = Propagation.MANDATORY)
    public BoxInfo giveBox(AdminCall by, Long accountId, JsonNode rewardJson, Instant expiresAt) {
        Reward reward;
        try {
            reward = Reward.read(rewardJson);
            rewards.checkGift(reward);
            if (expiresAt != null && !expiresAt.isAfter(clock.instant())) {
                throw new IllegalArgumentException("expiresAt is in the past");
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BOX_INVALID", e.getMessage());
        }
        Player player = profiles.lock(accountId);
        long auditId = audit.write(by, "BOX_GIVE", "ACCOUNT", accountId, "reward", reward.toJson(), "expiresAt", expiresAt);
        return boxes.give(player, reward, expiresAt, auditId);
    }

    /** A bad name becomes Tank + 5 digits (D108). The player can choose a new one at once. */
    public PlayerDetails resetNickname(AdminCall by, Long accountId) {
        return transactions.run(() -> {
            Player player = profiles.lock(accountId);
            audit.write(by, "NICKNAME_RESET", "ACCOUNT", accountId, "old", player.getNickname() + "#" + player.tagText());
            names.resetNickname(player);
            return details(player);
        });
    }

    private PlayerDetails details(Player player) {
        return new PlayerDetails(PlayerInfo.of(player), progression.info(player), cannons.features(player), tankClasses.info(player),
                wallets.info(player), inventory.items(player), loadouts.info(player));
    }
}
