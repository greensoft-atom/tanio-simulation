package io.tanio.lobby.contest.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.ContestType;
import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Instant;
import java.util.Map;
import lombok.Value;

/** A contest (guild-battles.md §5): its kind, name, time, rules and prizes; for the admin also how many prizes are paid. */
@Value
public class ContestInfo {
    long contestId;
    ContestType type;
    /** S3 for a season, else null. */
    String seasonKey;
    Map<String, String> name;
    ContestStatus status;
    StatPolicy statPolicy;
    int minGuildLevel;
    Integer maxGuilds;
    Instant registrationOpensAt;
    Instant registrationClosesAt;
    Instant startsAt;
    Instant endsAt;
    JsonNode rules;
    JsonNode prizes;
    Instant createdAt;
    /** Null for a draft: players don't see it. */
    Instant publishedAt;
    /** The admin only: the prize rows (one per placed guild, from CLOSING on), and how many are paid; else null. */
    Long prizeRows;
    Long prizesPaid;
}
