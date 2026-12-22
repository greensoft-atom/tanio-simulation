package io.tanio.gameserver.result;

import java.io.IOException;
import java.util.List;
import lombok.Value;

/** Sends results to ranking-service: POST /internal/results (ranking.md §3). Tests use a fake. */
public interface ResultSender {

    /**
     * @param body a JSON array of at most 500 results
     * @throws IOException when no ranking-service answered with 200: the results stay in the spool
     */
    Answer send(byte[] body) throws IOException;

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
