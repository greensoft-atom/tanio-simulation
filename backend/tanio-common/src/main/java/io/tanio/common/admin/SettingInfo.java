package io.tanio.common.admin;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import lombok.Value;

/** One switch of the table "setting". */
@Value
public class SettingInfo {

    String name;
    JsonNode value;
    Long updatedBy;
    Instant updatedAt;
}
