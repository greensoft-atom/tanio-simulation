package io.tanio.game.data;

import java.util.Locale;

/**
 * The game modes (game-modes.md §1). The name is used in settings (mode.FFA.enabled), tickets and results; the id is the
 * mode of the protocol (game-protocol.md §3.5). A mode can be played only if it has a file gamedata/modes/(name).json.
 */
public enum Mode {

    FFA(1),
    TEAMS2(2),
    TEAMS4(3),
    TAG(4),
    MAZE(5),
    DOMINATION(6),
    GUILD_WAR(7),
    GUILD_CLASH(8);

    private final int id;

    Mode(int id) {
        this.id = id;
    }

    public int id() {
        return id;
    }

    String file() {
        return "modes/" + name().toLowerCase(Locale.ROOT).replace("_", "-") + ".json";
    }

    /** @return the mode, or null for an unknown name */
    public static Mode ofName(String name) {
        for (Mode mode : values()) {
            if (mode.name().equals(name)) {
                return mode;
            }
        }
        return null;
    }
}
