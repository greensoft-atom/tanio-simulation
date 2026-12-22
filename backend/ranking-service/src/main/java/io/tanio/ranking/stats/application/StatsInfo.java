package io.tanio.ranking.stats.application;

import java.util.List;
import lombok.Value;

/** GET /me/stats and /players/{id}/stats: one entry per mode that was played, and the total. */
@Value
public class StatsInfo {
    long accountId;
    ModeStats total;
    List<ModeStats> modes;

    @Value
    public static class ModeStats {
        /** "ALL" in the total. */
        String mode;
        long games;
        long wins;
        /** Without bots. */
        long kills;
        long deaths;
        long bestScore;
        long playSeconds;
    }
}
