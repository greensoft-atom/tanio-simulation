package io.tanio.common.events;

/** The status of an account. Identity decides it, the other services keep a copy (event {@link AccountStatusChanged}). */
public enum AccountStatus {
    ACTIVE, BANNED, DELETED
}
