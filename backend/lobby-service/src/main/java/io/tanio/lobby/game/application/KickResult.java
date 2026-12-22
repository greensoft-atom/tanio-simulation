package io.tanio.lobby.game.application;

import java.util.List;
import lombok.Value;

/** Where a kick found the account, and which nodes didn't answer. */
@Value
public class KickResult {
    /** The nodes where the account had a tank. */
    List<Integer> foundOn;
    /** The nodes that are up but didn't answer the kick. */
    List<Integer> failedOn;

    public boolean isFound() {
        return !foundOn.isEmpty();
    }
}
