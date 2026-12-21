package io.tanio.common.admin;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The admin history (table "admin_audit"). Rows are only added, never changed or deleted. */
@RequiredArgsConstructor
public class AdminAudit {

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Clock clock;

    /**
     * Works only inside the transaction of the change itself: without the change there's no row, and without the row no change.
     *
     * @param details name, value, name, value … (old and new values). Never a password or a token
     * @return the id of the row, for example for the gem history
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long write(AdminCall by, String action, String targetType, Object targetId, Object... details) {
        String detailsJson = details.length == 0 ? null : toJson(details);
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement insert = connection.prepareStatement("INSERT INTO admin_audit (admin_account_id, action,"
                    + " target_type, target_id, reason, details, ip, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            insert.setLong(1, by.getAdminId());
            insert.setString(2, action);
            insert.setString(3, targetType);
            insert.setString(4, String.valueOf(targetId));
            insert.setString(5, by.getReason());
            insert.setString(6, detailsJson);
            insert.setString(7, by.getIp());
            insert.setTimestamp(8, Timestamp.from(clock.instant()));
            return insert;
        }, key);
        return key.getKey().longValue();
    }

    /** The newest rows. Every filter may be null. */
    public List<AuditEntry> find(String targetType, String targetId, Long adminId, Long beforeId, int limit) {
        StringBuilder sql = new StringBuilder("SELECT * FROM admin_audit WHERE 1 = 1");
        List<Object> values = new ArrayList<>();
        filter(sql, values, " AND target_type = ?", targetType);
        filter(sql, values, " AND target_id = ?", targetId);
        filter(sql, values, " AND admin_account_id = ?", adminId);
        filter(sql, values, " AND id < ?", beforeId);
        filter(sql, values, " ORDER BY id DESC LIMIT ?", limit);
        return jdbc.query(sql.toString(), (rs, i) -> read(rs), values.toArray());
    }

    private static void filter(StringBuilder sql, List<Object> values, String part, Object value) {
        if (value != null) {
            sql.append(part);
            values.add(value);
        }
    }

    private AuditEntry read(ResultSet rs) throws SQLException {
        return new AuditEntry(rs.getLong("id"), rs.getLong("admin_account_id"), rs.getString("action"),
                rs.getString("target_type"), rs.getString("target_id"), rs.getString("reason"),
                fromJson(rs.getString("details")), rs.getString("ip"), rs.getTimestamp("created_at").toInstant());
    }

    private String toJson(Object... details) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < details.length; i += 2) {
            map.put((String) details[i], details[i + 1]);
        }
        try {
            return json.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private JsonNode fromJson(String text) {
        try {
            return text == null ? null : json.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
