package io.tanio.player.wallet.application;

import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Blue gems that a guild leader paid from the treasury (GuildPayoutIssued, guild.md §3, D164, D172). Booked once per payout id, also
 * for a banned player or one that left the guild since: the gems left the treasury already, so they must arrive.
 */
@Service
@RequiredArgsConstructor
public class GuildPayouts {

    private final ProfileService profiles;
    private final WalletService wallet;

    /** Part of the transaction of the event inbox. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void credit(long accountId, long payoutId, long blue) {
        String refId = Long.toString(payoutId);
        Player player = profiles.lock(accountId); // the plain lock: also a banned player
        if (blue > 0 && !wallet.booked(accountId, WalletReason.GUILD_PAYOUT, refId)) {
            wallet.change(player, Currency.BLUE, blue, WalletReason.GUILD_PAYOUT, refId);
        }
    }
}
