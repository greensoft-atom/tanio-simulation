package io.tanio.gameserver.world;

import io.tanio.game.data.Stat;
import java.util.Arrays;
import lombok.Getter;

/**
 * Who plays a tank: the battle profile of the join ticket (lobby.md §4.2), or a bot. It doesn't change while the tank is in the
 * room; a takeover with a new ticket keeps the tank and its profile.
 */
@Getter
public final class Profile {

    /** 0 for a bot. */
    private final long accountId;
    private final boolean bot;
    private final String nickname;
    private final int tag;
    private final int stars;
    private final String avatar;
    private final String cannonShape;
    private final String skin;
    /** Bit n = class n is unlocked on the account. Bots have all classes. */
    private final long classMask;
    /** The persistent bonus per stat in percent (features and VIP), in the order of {@link Stat}. */
    private final double[] bonusPct;

    public Profile(long accountId, boolean bot, String nickname, int tag, int stars, String avatar, String cannonShape, String skin,
            long classMask, double[] bonusPct) {
        if (bonusPct.length != Stat.values().length) {
            throw new IllegalArgumentException("one bonus per stat is needed");
        }
        this.accountId = accountId;
        this.bot = bot;
        this.nickname = nickname;
        this.tag = tag;
        this.stars = stars;
        this.avatar = avatar;
        this.cannonShape = cannonShape;
        this.skin = skin;
        this.classMask = classMask;
        this.bonusPct = bonusPct.clone();
    }

    public double bonusPct(Stat stat) {
        return bonusPct[stat.ordinal()];
    }

    public boolean hasClass(int classIndex) {
        return classIndex >= 0 && classIndex < 64 && (classMask & 1L << classIndex) != 0;
    }

    @Override
    public String toString() {
        return (bot ? "bot " : "account " + accountId + " ") + nickname + " bonus " + Arrays.toString(bonusPct);
    }
}
