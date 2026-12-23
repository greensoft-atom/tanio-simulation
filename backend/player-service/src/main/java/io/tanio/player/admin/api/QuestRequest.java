package io.tanio.player.admin.api;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.player.liveops.application.QuestDefService.QuestChange;
import io.tanio.player.liveops.domain.QuestKind;
import io.tanio.player.liveops.domain.QuestObjective;
import java.util.Map;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** A complete quest. The other rules are in QuestDef and QuestDefService. */
@Getter
@Setter
class QuestRequest extends ReasonRequest {

    @Schema(description = "Stable name: 3 to 40 of A-Z, 0-9 and _. Fixed", example = "D_KILL_10")
    @NotNull
    private String code;
    @Schema(description = "Fixed")
    @NotNull
    private QuestKind kind;
    @Schema(description = "Per language: en is needed, ko is optional. At most 60 characters", example = "{\"en\": \"Destroy 10 tanks\"}")
    private Map<String, String> title;
    @Schema(description = "Fixed. REACH_PLAYER_LEVEL and LOGIN_DAYS only for overall quests; the match and guild objectives come later")
    @NotNull
    private QuestObjective objective;
    @Schema(description = "Fixed. Only results of this mode count, e.g. FFA. Empty = every mode")
    private String mode;
    @Schema(description = "Fixed. In minutes for PLAY_MINUTES", example = "10")
    @NotNull
    private Long target;
    @Schema(description = "Fixed. Gems, exp and countable items", example = "{\"blue\": 30, \"exp\": 100}")
    @NotNull
    private JsonNode reward;
    @Schema(description = "Fixed. Only for an overall quest: it opens when this overall quest is completed")
    private Long prevQuestId;
    @Schema(example = "1")
    @NotNull
    private Integer minPlayerLevel;
    @Schema(description = "The chance to be drawn into a daily set, 1 to 1000", example = "10")
    @NotNull
    private Integer weight;
    @Schema(example = "0")
    @NotNull
    private Integer sort;
    @Schema(description = "Switched off: not drawn any more, an overall quest is hidden. Today's sets keep it until the day ends")
    @NotNull
    private Boolean enabled;

    QuestChange toChange() {
        return new QuestChange(code, kind, title, objective, mode, target, reward, prevQuestId, minPlayerLevel, weight, sort, enabled);
    }
}
