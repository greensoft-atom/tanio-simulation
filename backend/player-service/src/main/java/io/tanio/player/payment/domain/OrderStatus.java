package io.tanio.player.payment.domain;

/** The life of an order (docs/backend/economy-and-shop.md, section 3). Only PAID has given gems. */
public enum OrderStatus {
    /** Waiting for the payment. */
    CREATED,
    /** Paid and the gems are given. */
    PAID,
    /** The payment API says it failed. */
    FAILED,
    /** Nothing came within the time of the order. */
    EXPIRED,
    /** Paid, but not the price of the order. No gems; an admin decides. */
    REVIEW,
    /** The money went back to the player, and the gems were taken back. */
    REVERSED,
    /** Closed without gems: an admin refused an order in REVIEW, or the money went back before any gems were given. */
    REFUSED;

    /** A payment that arrives for an order in this status gives the gems. Also late: the player has paid. */
    public boolean canBePaid() {
        return this == CREATED || this == FAILED || this == EXPIRED;
    }
}
