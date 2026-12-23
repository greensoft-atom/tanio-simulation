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

    /** The teams of a team mode (its file needs a base for each), 0 without teams. */
    public int teams() {
        switch (this) {
            case TEAMS2:
            case TAG:
            case DOMINATION:
            case GUILD_WAR:
                return 2;
            case TEAMS4:
            case GUILD_CLASH:
                return 4;
            default:
                return 0;
        }
    }

    /**
     * The fewest sides of a guild match: one per team, but a Guild Clash also starts with 3 guilds after a wait (D178), the 4th
     * team stays empty. 0 for the open modes.
     */
    public int fewestSides() {
        return this == GUILD_CLASH ? 3 : isClosed() ? teams() : 0;
    }

    /** A mode of matches (game-modes.md §8, D163): its file has a match part, its rooms play match after match. */
    public boolean isMatch() {
        return this == TAG || this == DOMINATION || this == GUILD_WAR || this == GUILD_CLASH;
    }

    /**
     * A guild mode (guild-battles.md §2, D165): closed rooms, opened by the lobby for one guild match with its lineup; only the
     * accounts on it may enter, and ordinary play never places anybody there.
     */
    public boolean isClosed() {
        return this == GUILD_WAR || this == GUILD_CLASH;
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
