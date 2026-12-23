package io.tanio.gameserver.result;

import io.tanio.game.data.BattleRules.EquipmentRules;
import io.tanio.game.data.Mode;
import io.tanio.game.result.LifeIds;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.world.EndedLife;
import java.util.LinkedHashMap;
import java.util.Map;

/** Turns a life that ended into the result for ranking (realtime-and-rooms.md §9). Bots have no results. */
public final class LifeResults {

    private LifeResults() {
    }

    /** @param friendly a life in a friendly guild match (D174) */
    public static LifeResult of(EndedLife life, int node, String roomId, Mode mode, boolean friendly) {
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
                .itemsUsed(itemsUsed(life.getItemsUsed()))
                .guildId(life.getTank().profile.getGuildId())
                .match(life.getMatch())
                .friendly(friendly ? Boolean.TRUE : null)
                .build();
    }

    /** Item code → uses in the life (the player-service takes them from the inventory); null if none was used. */
    static Map<String, Integer> itemsUsed(int[] used) {
        Map<String, Integer> map = null;
        for (int id = 1; id < used.length && id <= EquipmentRules.CODES.size(); id++) {
            if (used[id] > 0) {
                if (map == null) {
                    map = new LinkedHashMap<>();
                }
                map.put(EquipmentRules.CODES.get(id - 1), used[id]);
            }
        }
        return map;
    }
}
