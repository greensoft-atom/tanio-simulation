package io.tanio.player.profile.application;

import io.tanio.player.profile.domain.Player;

/**
 * Sends the public card of a player to the other services (ProfileChanged, ranking.md §6). Called by {@link ProfileService} just
 * before the commit of a transaction in which the player's profile_version rose. Built by a module above, which knows the look.
 */
public interface ProfileCards {

    /** @param player locked; its changes of this transaction are in it */
    void changed(Player player);
}
