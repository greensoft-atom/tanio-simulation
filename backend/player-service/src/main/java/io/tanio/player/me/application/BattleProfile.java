package io.tanio.player.me.application;

import io.tanio.player.shop.application.LookCodes;
import java.util.List;
import java.util.Map;
import lombok.Value;

/**
 * What the game-server needs of a player (lobby.md §4.2): GET /internal/players/{id}/battle-profile, asked by the lobby for every
 * ticket. The game-server knows no persistent rules: it only multiplies with bonusPct.
 */
@Value
public class BattleProfile {
    Long accountId;
    String nickname;
    int tag;
    int level;
    int vipLevel;
    /** Cannon stars, 0-5, shown in the roster. */
    int stars;
    /** Feature bonus + VIP bonus per stat, cut at the setting bonus.cap-pct: 8 numbers in the order of the stats. */
    List<Double> bonusPct;
    /** Every class unlocked on the account, the five free ones too. */
    List<String> classes;
    LookCodes look;
    long profileVersion;
    /** The equipment of the 4 slots: item code → owned, in slot order, without empty slots (economy-and-shop.md §4.1). */
    Map<String, Integer> equipment;
}
