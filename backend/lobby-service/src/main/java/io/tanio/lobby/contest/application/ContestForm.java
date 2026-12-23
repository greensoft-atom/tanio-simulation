package io.tanio.lobby.contest.application;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import lombok.Value;

/**
 * What an admin gives for a contest (administration.md §4.5): for a new one, what is missing takes its default if it has one; for a
 * change, what is missing stays. Only a draft changes its rules, level and window.
 */
@Value
public class ContestForm {

    /** {"en": "...", "ko": "..."} */
    JsonNode name;
    /** A points event: modes, perKill, perWin, perThousandScore, topMembers (guild-battles.md §5.2). */
    JsonNode rules;
    JsonNode prizes;
    Integer minGuildLevel;
    Instant startsAt;
    Instant endsAt;

    boolean isEmpty() {
        return name == null && prizes == null && !changesTheDraft();
    }

    /** It changes what only a draft may change. */
    boolean changesTheDraft() {
        return rules != null || minGuildLevel != null || startsAt != null || endsAt != null;
    }
}
