package io.tanio.gameserver.result;

import java.io.IOException;
import java.util.List;
import lombok.Value;

/** Sends results to ranking-service: POST /internal/results (ranking.md §3). Tests use a fake. */
public interface ResultSender {

    /**
     * @param body a JSON array of at most {@link ResultSpool#MAX_PER_FILE} results (ranking takes up to 500)
     * @throws IOException       when no ranking-service answered with 200: the results stay in the spool and are sent again
     * @throws RejectedException when ranking-service refused the whole body (400, 413, 422): sending it again can't help
     */
    Answer send(byte[] body) throws IOException, RejectedException;

    /** Ranking-service refused the whole body; the spool keeps it in refused/ and goes on with the next file. */
    class RejectedException extends Exception {

        private static final long serialVersionUID = 1L;

        public RejectedException(String message) {
            super(message);
        }
    }

    /** The answer of ranking-service. */
    @Value
    class Answer {
        int stored;
        int duplicates;
        List<Refused> refused;
    }

    /** A result that ranking-service doesn't take: a bug, kept in spool/refused/. */
    @Value
    class Refused {
        String lifeId;
        String reason;
    }
}
