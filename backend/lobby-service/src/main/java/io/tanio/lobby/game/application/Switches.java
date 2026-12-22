package io.tanio.lobby.game.application;

import java.beans.ConstructorProperties;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Value;

/**
 * The switches of a game-server (D116, D124): the open modes, bots on or off, and the tanks a room is filled up to. The lobby keeps
 * them in its setting table and sends them to every node whose status shows other values.
 */
@Value
public class Switches {

    /** A room has 20 seats; the game-server refuses more. */
    public static final int MAX_FILL_TO = 20;

    /** Mode names, sorted, so two lists with the same modes are equal. */
    List<String> modes;
    boolean botsEnabled;
    int botsFillTo;

    @ConstructorProperties({"modes", "botsEnabled", "botsFillTo"})
    public Switches(List<String> modes, boolean botsEnabled, int botsFillTo) {
        List<String> sorted = new ArrayList<>(modes == null ? Collections.<String>emptyList() : modes);
        Collections.sort(sorted);
        this.modes = Collections.unmodifiableList(sorted);
        this.botsEnabled = botsEnabled;
        this.botsFillTo = botsFillTo;
    }

    public boolean isOpen(String mode) {
        return modes.contains(mode);
    }
}
