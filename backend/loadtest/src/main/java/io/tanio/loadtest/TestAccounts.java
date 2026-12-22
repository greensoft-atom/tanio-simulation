package io.tanio.loadtest;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import org.springframework.security.crypto.bcrypt.BCrypt;

/**
 * The accounts load00001, load00002, … in the dev identity database (load-test.md §3.1). One BCrypt hash for all, so 2,000
 * accounts cost one hash, not 2,000. They are normal players; env/db.sh reset all removes them.
 */
final class TestAccounts {

    static final String PASSWORD = "load-test-password";

    private TestAccounts() {
    }

    static String username(int number) {
        return String.format("load%05d", number);
    }

    /** Creates the missing accounts and unlocks the others: an earlier run may have failed logins. */
    static void make(LocalSettings settings, int first, int count) throws SQLException {
        String hash = BCrypt.hashpw(PASSWORD, BCrypt.gensalt(10)); // cost 10, like identity-service
        try (Connection db = settings.connect("tanio_identity");
                PreparedStatement insert = db.prepareStatement("INSERT INTO account (username, password_hash, created_at)"
                        + " VALUES (?, ?, UTC_TIMESTAMP(3)) AS new ON DUPLICATE KEY UPDATE password_hash = new.password_hash,"
                        + " failed_logins = 0, failed_since = NULL, locked_until = NULL")) {
            db.setAutoCommit(false);
            for (int i = 0; i < count; i++) {
                insert.setString(1, username(first + i));
                insert.setString(2, hash);
                insert.addBatch();
                if (i % 500 == 499 || i == count - 1) {
                    insert.executeBatch();
                }
            }
            db.commit();
        }
    }
}
