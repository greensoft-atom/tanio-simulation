package io.tanio.gameserver.lobby;

import io.tanio.game.data.Mode;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import lombok.Value;

/**
 * The switches that admins change while the game runs, kept in lobby's setting table and sent here by PUT /internal/switches (D116).
 * The status shows them, and the lobby sends its values when they differ. Until then the defaults hold: every mode this server can
 * run is open, bots on, 8 tanks.
 */
@Value
public class GameSwitches {

    /** A room is filled with bots up to this many tanks (FFA and 2 Teams have 20 seats, 4 Teams 24). */
    public static final int MAX_FILL_TO = 20;
    public static final int DEFAULT_FILL_TO = 8;

    /** The modes that take new reservations; running rooms of a closed mode play on. */
    Set<Mode> modes;
    boolean botsEnabled;
    int botsFillTo;

    public GameSwitches(Set<Mode> modes, boolean botsEnabled, int botsFillTo) {
        if (botsFillTo < 0 || botsFillTo > MAX_FILL_TO) {
            throw new IllegalArgumentException("botsFillTo must be 0 to " + MAX_FILL_TO);
        }
        this.modes = Collections.unmodifiableSet(modes.isEmpty() ? EnumSet.noneOf(Mode.class) : EnumSet.copyOf(modes));
        this.botsEnabled = botsEnabled;
        this.botsFillTo = botsFillTo;
    }

    public static GameSwitches defaults(Set<Mode> playable) {
        return new GameSwitches(playable, true, DEFAULT_FILL_TO);
    }

    public boolean isOpen(Mode mode) {
        return modes.contains(mode);
    }
}
