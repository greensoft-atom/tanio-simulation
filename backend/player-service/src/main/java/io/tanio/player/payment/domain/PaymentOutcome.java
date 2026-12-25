package io.tanio.player.payment.domain;

/** What a message of the payment API changed. Stored with the message in payment_event. */
public enum PaymentOutcome {
    /** Order PAID, gems given. */
    CREDITED,
    /** Nothing new: the order has this status already. */
    ALREADY_DONE,
    /** Order REVIEW: another amount or currency than the price. */
    WRONG_AMOUNT,
    /** Order FAILED. */
    FAILED,
    /** Order REVERSED, gems taken back. */
    REVERSED,
    /** Order REFUSED: the money went back before any gems were given. A later "paid" of this payment gives nothing. */
    CLOSED_BY_REFUND,
    /** The message doesn't fit the status of the order, for example "failed" for a paid order. Nothing changed. */
    IGNORED,
    /** An admin must look: there's no such order. */
    UNKNOWN_ORDER,
    /** An admin must look: the payment id belongs to another order already. */
    TX_ID_USED,
    /** An admin must look: the order was paid twice, with two different payments. The second one must be paid back. */
    PAID_TWICE;

    /** Something that a person must clear up. The nightly check counts them. */
    public boolean needsAdmin() {
        return this == UNKNOWN_ORDER || this == TX_ID_USED || this == PAID_TWICE;
    }
}
