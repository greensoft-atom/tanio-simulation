package io.tanio.player.profile.application;

import io.tanio.player.economy.domain.Currency;
import io.tanio.player.economy.domain.Loadout;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.application.ProgressionSummary;
import java.util.Map;
import lombok.Value;

/** Everything that the own profile page needs. The controller turns it into the JSON answer. */
@Value
public class MyProfile {

    Player player;
    ProgressionSummary progression;
    Map<Currency, Long> wallet;
    Loadout loadout;
}
