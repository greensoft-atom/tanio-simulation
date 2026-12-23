package io.tanio.player.liveops.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.player.liveops.domain.QuestDef;
import io.tanio.player.liveops.domain.QuestKind;
import io.tanio.player.liveops.domain.QuestObjective;
import java.util.Map;
import lombok.Builder;
import lombok.Value;

/** A quest definition, for the admin. A GET answer can be sent back with PUT. */
@Value
@Builder
public class QuestInfo {
    Long id;
    String code;
    QuestKind kind;
    Map<String, String> title;
    QuestObjective objective;
    String mode;
    long target;
    /** The format of Reward without the parts that are 0. */
    JsonNode reward;
    Long prevQuestId;
    int minPlayerLevel;
    int weight;
    int sort;
    boolean enabled;

    static QuestInfo of(Quest quest) {
        QuestDef def = quest.getDef();
        return QuestInfo.builder().id(def.getId()).code(def.getCode()).kind(def.getKind()).title(quest.getTitle())
                .objective(def.getObjective()).mode(def.getModeFilter()).target(def.getTarget()).reward(quest.getReward().toJson())
                .prevQuestId(def.getPrevQuestId()).minPlayerLevel(def.getMinPlayerLevel()).weight(def.getWeight()).sort(def.getSort())
                .enabled(def.getEnabled()).build();
    }
}
