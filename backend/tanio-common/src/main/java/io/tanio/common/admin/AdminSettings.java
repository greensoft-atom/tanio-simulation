package io.tanio.common.admin;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.Json;
import io.tanio.common.data.Settings;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Shows and changes the switches of the table "setting". New switches are added in seed.sql, not here. A value must have the JSON
 * type of the old one, and pass the {@link SettingCheck}s of the service.
 */
@RequiredArgsConstructor
public class AdminSettings {

    private final JdbcTemplate jdbc;
    private final Json json;
    private final Settings settings;
    private final AdminAudit audit;
    private final Transactions transactions;
    private final Clock clock;
    private final List<SettingCheck> checks;

    public List<SettingInfo> all() {
        return jdbc.query("SELECT * FROM setting ORDER BY name", (rs, i) -> read(rs));
    }

    /** The new value works in this instance at once. */
    public SettingInfo change(AdminCall by, String name, JsonNode value) {
        SettingInfo result = transactions.run(() -> store(by, name, value));
        settings.readAgain();
        return result;
    }

    private SettingInfo store(AdminCall by, String name, JsonNode value) {
        SettingInfo old = jdbc.query("SELECT * FROM setting WHERE name = ? FOR UPDATE", (rs, i) -> read(rs), name).stream()
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SETTING_NOT_FOUND", "There's no setting '" + name + "'"));
        if (!fits(old.getValue(), value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SETTING_WRONG_TYPE",
                    "The new value must be of the same kind as the old one, which is " + old.getValue());
        }
        for (SettingCheck check : checks) {
            String problem = check.problem(name, old.getValue(), value);
            if (problem != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "SETTING_WRONG_VALUE", problem);
            }
        }
        Instant now = clock.instant();
        jdbc.update("UPDATE setting SET value = ?, updated_by = ?, updated_at = ? WHERE name = ?",
                value.toString(), by.getAdminId(), Timestamp.from(now), name);
        audit.write(by, "SETTING_CHANGE", "SETTING", name, "old", old.getValue(), "new", value);
        return new SettingInfo(name, value, by.getAdminId(), now);
    }

    /** The same JSON type. A whole number stays a whole number that isn't negative, because the code reads it as int. */
    static boolean fits(JsonNode old, JsonNode value) {
        if (old.getNodeType() != value.getNodeType()) {
            return false;
        }
        return !old.isIntegralNumber() || value.isIntegralNumber() && value.canConvertToInt() && value.intValue() >= 0;
    }

    private SettingInfo read(ResultSet rs) throws SQLException {
        long updatedBy = rs.getLong("updated_by");
        Long admin = rs.wasNull() ? null : updatedBy;
        return new SettingInfo(rs.getString("name"), json.tree(rs.getString("value")), admin, rs.getTimestamp("updated_at").toInstant());
    }
}
