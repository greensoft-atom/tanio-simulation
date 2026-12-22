package io.tanio.lobby.play.application;

import java.util.List;
import java.util.Map;
import lombok.Value;

/** What player-service says about a player for the battle (lobby.md §4.2): GET /internal/players/{id}/battle-profile. */
@Value
public class BattleProfile {

    long accountId;
    String nickname;
    int tag;
    int level;
    int vipLevel;
    int stars;
    /** Feature bonus + VIP bonus per stat in percent, already cut at bonus.cap-pct: 8 numbers in the order of the stats. */
    List<Double> bonusPct;
    /** Every class unlocked on the account, the free ones too. */
    List<String> classes;
    Look look;
    long profileVersion;
    /** Equipment of the slots: item code → owned; null from a player-service before step 3d. */
    Map<String, Integer> equipment;

    /** Item codes; empty = the standard look. */
    @Value
    public static class Look {
        String avatar;
        String cannonShape;
        String skin;
    }
}
