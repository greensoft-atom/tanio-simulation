package io.tanio.player.shop.application;

import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.player.profile.application.NameService;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.wallet.application.WalletInfo;
import io.tanio.player.wallet.application.WalletService;
import io.tanio.player.wallet.domain.Currency;
import io.tanio.player.wallet.domain.WalletReason;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * The fee for a new guild, step 2 of database.md §5 (guild.md §1, D154). The lobby reserved the name and tag with a guild in
 * CREATING and asks here; it may ask again for the same guild (a lost answer, its job after 2 minutes). The guild id is the
 * reference of the wallet row, so the gems are taken only once.
 */
@Service
@RequiredArgsConstructor
public class GuildFeeService {

    private final ProfileService profiles;
    private final WalletService wallet;
    private final NameService names;
    private final Transactions transactions;

    /**
     * Takes the blue gems after checking the ban and the blocked words. A fee that was taken already is the answer for good: a
     * second call for the same guild answers 200 and takes nothing, also after a ban or a new blocked word. Otherwise the lobby
     * would delete a guild that was paid for (its first answer can be lost).
     *
     * @return the wallet after it
     */
    public WalletInfo pay(Long accountId, long guildId, long blue, String name, String tag) {
        String refId = Long.toString(guildId);
        return transactions.run(() -> {
            Player player = profiles.lock(accountId);
            if (!wallet.booked(accountId, WalletReason.GUILD_CREATE, refId)) {
                if (!player.isActive()) {
                    throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_BANNED", "This account is banned");
                }
                if (!names.allowed(name) || !names.allowed(tag)) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "GUILD_NAME_NOT_ALLOWED",
                            "This guild name or tag isn't allowed. Please choose another one");
                }
                wallet.spend(player, Currency.BLUE, blue, WalletReason.GUILD_CREATE, refId);
            }
            return wallet.info(player);
        });
    }
}
