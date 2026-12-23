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
    /** A points event; a tournament's end follows from its start and size. */
    Instant endsAt;
    /** A tournament: 8, 16 or 32. */
    Integer maxGuilds;
    /** A tournament: registration from … to …, at least 30 minutes before the start. */
    Instant registrationOpensAt;
    Instant registrationClosesAt;

    boolean isEmpty() {
        return name == null && prizes == null && !changesTheDraft();
    }

    /** It changes what only a draft may change. */
    boolean changesTheDraft() {
        return rules != null || minGuildLevel != null || startsAt != null || endsAt != null || hasTournamentParts();
    }

    boolean hasTournamentParts() {
        return maxGuilds != null || registrationOpensAt != null || registrationClosesAt != null;
    }
}
