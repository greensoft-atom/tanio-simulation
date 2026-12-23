package io.tanio.lobby.guild.domain;

/** The tier of a guild by its effective rating (guild-battles.md §5.1, D182): on the guild page, the boards and the season prizes. */
public enum GuildTier {
    BRONZE(0),
    SILVER(1100),
    GOLD(1250),
    PLATINUM(1400),
    DIAMOND(1600);

    private final int from;

    GuildTier(int from) {
        this.from = from;
    }

    /** The lowest rating of the tier. */
    public int from() {
        return from;
    }

    public static GuildTier of(int rating) {
        GuildTier[] tiers = values();
        for (int i = tiers.length - 1; i > 0; i--) {
            if (rating >= tiers[i].from) {
                return tiers[i];
            }
        }
        return BRONZE;
    }
}
