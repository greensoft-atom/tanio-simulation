package io.tanio.player.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.web.PageResponse;
import io.tanio.player.profile.application.PlayerInfo;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.CannonService;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.shop.application.LoadoutService;
import io.tanio.player.wallet.application.WalletEntry;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What an admin can do with players. Every change and its row in the admin history are one transaction. */
@Service
@RequiredArgsConstructor
public class AdminPlayerService {

    private final ProfileService profiles;
    private final ProgressionService progression;
    private final CannonService cannons;
    private final WalletService wallets;
    private final LoadoutService loadouts;
    private final AdminAudit audit;

    public PageResponse<PlayerInfo> search(String name, Long cursor, int limit) {
        return profiles.search(name, cursor, limit);
    }

    public PlayerDetails details(Long accountId) {
        Player player = profiles.get(accountId);
        return new PlayerDetails(PlayerInfo.of(player), progression.info(accountId, player.getLevel()),
                cannons.info(accountId), wallets.info(accountId), loadouts.info(accountId));
    }

    public PageResponse<WalletEntry> walletHistory(Long accountId, Long cursor, int limit) {
        profiles.get(accountId); // an unknown id is a 404, not an empty list
        return wallets.history(accountId, cursor, limit);
    }

    /**
     * Gives or takes gems, also for a banned player. The history row of the gems has the id of the row in the admin history.
     *
     * @param amount + or −. The balance can't go below 0
     */
    @Transactional
    public PlayerDetails changeGems(AdminCall by, Long accountId, Currency currency, long amount) {
        profiles.lock(accountId);
        long auditId = audit.write(by, "GEMS_CHANGE", "ACCOUNT", accountId,
                "currency", currency, "amount", amount, "before", wallets.info(accountId));
        wallets.change(accountId, currency, amount, WalletReason.ADMIN, String.valueOf(auditId));
        return details(accountId);
    }
}
