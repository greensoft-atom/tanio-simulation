package io.tanio.gameserver.result;

import io.tanio.game.data.Mode;
import io.tanio.game.result.LifeIds;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.world.EndedLife;

/** Turns a life that ended into the result for ranking (realtime-and-rooms.md §9). Bots have no results. */
public final class LifeResults {

    private LifeResults() {
    }

    public static LifeResult of(EndedLife life, int node, String roomId, Mode mode) {
        return LifeResult.builder()
                .lifeId(LifeIds.create(life.getEndedAt()))
                .accountId(life.getTank().accountId())
                .mode(mode.name())
                .node(node)
                .roomId(roomId)
                .startedAt(life.getStartedAt())
                .endedAt(life.getEndedAt())
                .score(life.getScore())
                .earned(life.getEarned())
                .maxLevel(life.getMaxLevel())
                .kills(life.getKills())
                .botKills(life.getBotKills())
                .shapes(life.getShapes())
                .gems(life.getGems())
                .activeSeconds((int) life.getActiveSeconds())
                .endReason(life.getReason().name())
                .killerAccountId(life.getKillerAccountId() == 0 ? null : life.getKillerAccountId())
                .team(life.getTank().team == 0 ? null : life.getTank().team)
                .build();
    }
}
