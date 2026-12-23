package io.tanio.player.me.application;

import io.tanio.player.profile.application.GuildCards;
import io.tanio.player.profile.application.NameService;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.shop.application.LoadoutService;
import io.tanio.player.wallet.application.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Collects the own profile and the public card from the modules below. */
@Service
@RequiredArgsConstructor
public class MeService {

    private final PlayerCreator creator;
    private final ProfileService profiles;
    private final NameService names;
    private final ProgressionService progression;
    private final WalletService wallets;
    private final LoadoutService loadouts;
    private final GuildCards guilds;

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
        return MyProfile.of(player, names.info(player), progression.info(player), wallets.info(player), loadouts.info(player));
    }

    /** What every player can see of another one (D109). Not for deleted accounts. */
    public PlayerCard card(Long accountId) {
        Player player = profiles.getShown(accountId);
        return PlayerCard.of(player, progression.info(player), loadouts.info(player), guilds.shown(player.getGuildId()).orElse(null));
    }
}
