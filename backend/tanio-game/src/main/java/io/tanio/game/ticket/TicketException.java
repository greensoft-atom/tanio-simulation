package io.tanio.game.ticket;

import io.tanio.game.protocol.Codes;

/** A ticket that can't be used. The game-server answers it with {@link #refuse()} (game-protocol.md §10). */
public class TicketException extends Exception {

    public enum Reason {
        /** Not a ticket, a wrong signature, or claims that are missing or wrong. */
        INVALID(Codes.Refuse.TICKET_INVALID),
        /** The ticket was good, but its time is over. */
        EXPIRED(Codes.Refuse.TICKET_EXPIRED);

        private final Codes.Refuse refuse;

        Reason(Codes.Refuse refuse) {
            this.refuse = refuse;
        }
    }

    private final Reason reason;

    TicketException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    TicketException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public Codes.Refuse refuse() {
        return reason.refuse;
    }
}
