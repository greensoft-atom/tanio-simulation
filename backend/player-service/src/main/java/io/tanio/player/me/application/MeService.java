package io.tanio.player.me.application;

import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.shop.application.LoadoutService;
import io.tanio.player.wallet.application.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Collects the own profile from the modules below. */
@Service
@RequiredArgsConstructor
public class MeService {

    private final PlayerCreator creator;
    private final ProfileService profiles;
    private final ProgressionService progression;
    private final WalletService wallets;
    private final LoadoutService loadouts;

    /** For events: a new player normally exists before the first request. */
    public void createIfMissing(Long accountId) {
        creator.createIfMissing(accountId);
    }

    /** The own profile. Creates the player if this is the first request of the account. */
    public MyProfile myProfile(Long accountId) {
        Player player = profiles.find(accountId).orElseGet(() -> {
            creator.createIfMissing(accountId);
            return profiles.get(accountId);
        });
        return new MyProfile(player, progression.info(accountId, player.getLevel()),
                wallets.info(accountId), loadouts.info(accountId));
    }
}
