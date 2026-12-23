package io.tanio.lobby.contest.application;

import io.tanio.lobby.guild.application.GuildBadge;
import io.tanio.lobby.guild.domain.GuildTier;
import java.time.Instant;
import lombok.Value;

/**
 * One place of a contest's standings. A running season: the order now, by the season rating, with the prize it would get; from the
 * close: the places as they were written, with the prize and when it was paid.
 */
@Value
public class ContestStanding {
    int place;
    GuildBadge guild;
    /** A season: its season rating. */
    long points;
    /** A season: its ranked wars in the season; else null. */
    Integer rankedWars;
    /** A season: the tier of its season rating; else null. */
    GuildTier tier;
    long treasuryBlue;
    boolean box;
    /** Null until paid, and while the contest runs. */
    Instant paidAt;
}
