package io.tanio.player.shop.application;

import io.tanio.player.profile.domain.Player;
import io.tanio.player.shop.domain.Loadout;
import io.tanio.player.shop.domain.LoadoutRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LoadoutService {

    private final LoadoutRepository loadouts;

    /** The standard look and 4 empty slots. Part of the transaction that creates a player. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void createStandard(Long accountId) {
        loadouts.save(Loadout.standard(accountId));
    }

    public LoadoutInfo info(Player player) {
        Loadout loadout = loadouts.findById(player.getAccountId())
                .orElseThrow(() -> new IllegalStateException("Player " + player.getAccountId() + " has no loadout"));
        return new LoadoutInfo(loadout.getAvatarItemId(), loadout.getCannonShapeItemId(), loadout.getSkinItemId(), loadout.slots());
    }
}
