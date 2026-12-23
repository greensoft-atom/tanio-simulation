package io.tanio.player.liveops.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.admin.SettingCheck;
import org.springframework.stereotype.Component;

/** quest.daily-count: 0 (no daily quests) to 20, without the VIP extra. */
@Component
class QuestCountCheck implements SettingCheck {

    static final String NAME = "quest.daily-count";
    static final int MAX = 20;

    @Override
    public String problem(String name, JsonNode oldValue, JsonNode newValue) {
        if (!NAME.equals(name)) {
            return null;
        }
        long count = newValue.asLong(-1);
        return count >= 0 && count <= MAX ? null : NAME + " must be 0 to " + MAX;
    }
}
