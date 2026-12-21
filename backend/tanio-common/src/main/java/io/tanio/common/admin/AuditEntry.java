package io.tanio.common.admin;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import lombok.Value;

/** One row of the admin history. */
@Value
public class AuditEntry {

    Long id;
    Long adminId;
    String action;
    String targetType;
    String targetId;
    String reason;
    /** Old and new values, different for each action. */
    JsonNode details;
    String ip;
    Instant createdAt;
}
