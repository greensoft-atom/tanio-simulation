package io.tanio.player.profile.application;

import io.tanio.player.economy.application.EconomyService;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.profile.domain.PlayerRepository;
import io.tanio.player.progression.application.ProgressionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final PlayerRepository players;
    private final PlayerCreator creator;
    private final ProgressionService progression;
    private final EconomyService economy;

    /** The own profile. Creates the player if this is the first request of the account. */
    public MyProfile myProfile(Long accountId) {
        Player player = players.findById(accountId).orElseGet(() -> {
            creator.createIfMissing(accountId);
            return players.findById(accountId).orElseThrow(IllegalStateException::new);
        });
        return new MyProfile(player, progression.summary(accountId, player.getLevel()),
                economy.balances(accountId), economy.loadout(accountId));
    }
}
