package io.tanio.common.data;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.error.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.codec.Hex;

/**
 * A phone with a bad connection sends "upgrade" twice, but the player pays once. The client makes a new key for every
 * new wish and sends it in the header Idempotency-Key; a repeat has the same key and gets the first answer again
 * (table "idempotent_request").
 */
@RequiredArgsConstructor
public class IdempotentRequests {

    public static final String HEADER = "Idempotency-Key";

    private static final Pattern VALID_KEY = Pattern.compile("[A-Za-z0-9-]{8,64}");

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Transactions transactions;
    private final Clock clock;

    /**
     * Runs the action and stores its answer, everything in one transaction. If the action refuses (ApiException),
     * nothing is stored, so the same key may be used again.
     *
     * @param endpoint what is requested, for example "POST /me/features/3/upgrade"
     * @param request  the body. The same key with another body is a mistake in the client
     */
    public <T> T once(Long accountId, String key, String endpoint, Object request, Class<T> answerType, Supplier<T> action) {
        if (!VALID_KEY.matcher(key).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", HEADER + ": 8-64 letters, digits or -, for example a UUID");
        }
        String hash = sha256(endpoint + " " + write(request));
        return transactions.run(() -> {
            // This insert comes first on purpose: a second request with the same key waits here until the first one is finished.
            int isNew = jdbc.update("INSERT IGNORE INTO idempotent_request (account_id, idem_key, endpoint, request_hash, status_code, created_at)"
                    + " VALUES (?, ?, ?, ?, 200, ?)", accountId, key, endpoint, hash, Timestamp.from(clock.instant()));
            if (isNew == 0) {
                return firstAnswer(accountId, key, hash, answerType);
            }
            T answer = action.get();
            jdbc.update("UPDATE idempotent_request SET response = ? WHERE account_id = ? AND idem_key = ?", write(answer), accountId, key);
            return answer;
        });
    }

    private <T> T firstAnswer(Long accountId, String key, String hash, Class<T> answerType) {
        return jdbc.queryForObject("SELECT request_hash, response FROM idempotent_request WHERE account_id = ? AND idem_key = ?",
                (rs, i) -> {
                    if (!hash.equals(rs.getString(1))) {
                        throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                                "This " + HEADER + " was already used for another request. Make a new key for every new request");
                    }
                    return read(rs.getString(2), answerType);
                }, accountId, key);
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private <T> T read(String text, Class<T> type) {
        try {
            return json.readValue(text, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(String text) {
        try {
            return new String(Hex.encode(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
