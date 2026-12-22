package io.tanio.ranking.results.application;

import java.util.List;
import lombok.Value;

/** The answer of POST /internal/results (ranking.md §3). The game-server keeps the refused results in spool/refused/. */
@Value
public class TakeAnswer {
    int stored;
    int duplicates;
    List<Refusal> refused;

    @Value
    public static class Refusal {
        /** Empty if the result had none. */
        String lifeId;
        String reason;
    }
}
