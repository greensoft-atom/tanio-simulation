package io.tanio.player.profile.application;

import io.tanio.player.profile.domain.Player;
import lombok.Value;

/** Month and day, without the year (D59). */
@Value
public class Birthday {

    int month;
    int day;

    /** @return null if the player hasn't set it */
    public static Birthday of(Player player) {
        return player.hasBirthday() ? new Birthday(player.getBirthMonth(), player.getBirthDay()) : null;
    }
}
