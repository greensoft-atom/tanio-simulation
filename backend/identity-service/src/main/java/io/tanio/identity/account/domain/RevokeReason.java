package io.tanio.identity.account.domain;

/** Why a login session ended before its time. */
public enum RevokeReason {
    /** The player logged out on this device. */
    LOGOUT,
    /** The password was changed or reset. */
    PASSWORD,
    BAN,
    /** An old refresh token was used again: probably it was stolen. */
    REUSE,
    /** An admin logged the player out. */
    ADMIN,
    /** The player ended it from another device, or from this one in the list of devices. */
    USER,
    /** A new login, and the account was logged in on too many devices (tanio.auth.max-sessions): the oldest one ends. */
    TOO_MANY
}
