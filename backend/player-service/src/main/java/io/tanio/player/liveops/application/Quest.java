package io.tanio.player.liveops.application;

import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import io.tanio.player.liveops.domain.QuestDef;
import java.util.Map;
import lombok.Value;

/** A quest definition as it is kept in memory: with its title and reward read. */
@Value
class Quest {
    QuestDef def;
    Map<String, String> title;
    Reward reward;

    static Quest of(QuestDef def, Json json) {
        return new Quest(def, CampaignInfo.texts(json, def.getTitle()), Reward.read(json.tree(def.getReward())));
    }

    Long id() {
        return def.getId();
    }
}
