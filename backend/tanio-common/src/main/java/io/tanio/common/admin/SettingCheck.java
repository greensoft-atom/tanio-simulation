package io.tanio.common.admin;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * A rule for the value of a setting, besides its JSON type. A service that needs one makes it a bean; {@link AdminSettings} asks
 * every check before it stores a new value and refuses it with 400 SETTING_WRONG_VALUE.
 */
public interface SettingCheck {

    /**
     * Runs in the transaction that changes the setting, with the setting's row locked.
     *
     * @return what is wrong with the new value, or null if it may be stored or the setting isn't one of this check
     */
    String problem(String name, JsonNode oldValue, JsonNode newValue);
}
