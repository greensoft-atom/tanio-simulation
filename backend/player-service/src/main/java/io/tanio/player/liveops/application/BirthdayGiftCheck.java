package io.tanio.player.liveops.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.admin.SettingCheck;
import io.tanio.player.shop.application.RewardService;
import org.springframework.stereotype.Component;

/** reward.birthday-blue: 0 (no gift) up to the limit of every gift, so a typing mistake can't make a box that can't be read. */
@Component
class BirthdayGiftCheck implements SettingCheck {

    static final String NAME = "reward.birthday-blue";

    @Override
    public String problem(String name, JsonNode oldValue, JsonNode newValue) {
        if (!NAME.equals(name)) {
            return null;
        }
        long blue = newValue.asLong(-1);
        return blue >= 0 && blue <= RewardService.GIFT_MAX ? null : NAME + " must be 0 to " + RewardService.GIFT_MAX;
    }
}
