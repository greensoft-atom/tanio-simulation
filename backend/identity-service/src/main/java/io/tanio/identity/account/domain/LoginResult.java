package io.tanio.identity.account.domain;

public enum LoginResult {
    OK, BAD_PASSWORD, UNKNOWN_USER, LOCKED, BANNED,
    /** The password was right, but the servers are in maintenance (D106). */
    MAINTENANCE
}
