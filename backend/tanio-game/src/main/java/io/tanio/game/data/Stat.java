package io.tanio.game.data;

/**
 * The 8 stats of a tank. The order is the stat id of the protocol (0–7) and of the skill points (progression.md §2.2).
 * The JSON name is used in the game data files.
 */
public enum Stat {

    MAX_HEALTH("maxHealth"),
    /** Percent of max health per second, from 5 s after the last damage. */
    HEALTH_REGEN("healthRegen"),
    BODY_DAMAGE("bodyDamage"),
    /** The final speed of a bullet in u/s; it starts 10 faster. */
    BULLET_SPEED("bulletSpeed"),
    /** Damage of one bullet, not of the whole volley. */
    BULLET_DAMAGE("bulletDamage"),
    /** Volleys per second, so higher is faster. */
    RELOAD("reload"),
    /** Engine force; the top speed is 0.44 × this value. */
    MOVEMENT_SPEED("movementSpeed"),
    /** A budget that each hit of a bullet uses up. */
    PENETRATION("penetration");

    private static final Stat[] ALL = values();

    private final String jsonName;

    Stat(String jsonName) {
        this.jsonName = jsonName;
    }

    public String jsonName() {
        return jsonName;
    }

    /** @return the stat, or null for an unknown name */
    public static Stat ofJsonName(String name) {
        for (Stat stat : ALL) {
            if (stat.jsonName.equals(name)) {
                return stat;
            }
        }
        return null;
    }

    /** @throws IllegalArgumentException for an id outside 0–7 */
    public static Stat ofId(int id) {
        if (id < 0 || id >= ALL.length) {
            throw new IllegalArgumentException("There's no stat " + id);
        }
        return ALL[id];
    }
}
