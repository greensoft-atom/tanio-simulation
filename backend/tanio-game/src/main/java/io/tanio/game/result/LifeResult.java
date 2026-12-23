package io.tanio.game.result;

import io.tanio.game.data.Mode;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.Builder;
import lombok.Value;

/**
 * The result of one life (realtime-and-rooms.md §9). The game-server writes it as one JSON line into its spool and sends it to
 * ranking-service, which checks it with {@link #problem(Instant)} (ranking.md §3).
 *
 * <p>The fields are objects, not numbers, so ranking can read a result with a missing field and refuse only that one result, not
 * the whole call. For the same reason mode and end reason are texts: a game-server that knows a newer mode doesn't break the call.
 */
@Value
@Builder
public class LifeResult {

    /** endedAt may be this much later than the clock of ranking-service */
    public static final Duration FUTURE_TOLERANCE = Duration.ofMinutes(1);
    /** older results are refused: the nightly purge would delete them at once, and then they could be stored twice */
    public static final Duration MAX_AGE = Duration.ofDays(35);
    /** the column life_result.room_id of ranking-service; the ids of the game-server are like "3-1042" */
    public static final int MAX_ROOM_ID = 24;
    /** itemsUsed: at most so many kinds, codes as in item_def.code (40), at most 255 uses each (the most a ticket allows) */
    public static final int MAX_ITEM_KINDS = 8;
    public static final int MAX_ITEM_CODE = 40;
    public static final int MAX_ITEM_COUNT = 255;

    /** time-ordered UUID (D67) made by the game-server; a second delivery is ignored */
    UUID lifeId;
    Long accountId;
    /** {@link Mode} name */
    String mode;
    Integer node;
    String roomId;
    Instant startedAt;
    /** the game day of a result is the day of endedAt (UTC) */
    Instant endedAt;
    /** battle exp at the end, as on the screen */
    Long score;
    /** exp gained in this life: score minus the exp at the start (D117) */
    Long earned;
    /** highest battle level */
    Integer maxLevel;
    Integer kills;
    Integer botKills;
    Integer shapes;
    /** gems picked up, not their value */
    Integer gems;
    /** seconds alive and not idle */
    Integer activeSeconds;
    /** {@link EndReason} name */
    String endReason;
    /** null for bots, shapes and the other end reasons */
    Long killerAccountId;
    /** the team in a team mode (1 Blue, 2 Red, 3 Green, 4 Purple); null without teams. Not needed to store a result */
    Integer team;
    /**
     * equipment used in this life: code (LEVEL_UP, MINE, CAMO_NET, SCOPE) → uses; null or empty if none. player-service takes them
     * out of the inventory (economy-and-shop.md §4.1, D143). Not needed to store a result
     */
    Map<String, Integer> itemsUsed;
    /**
     * the guild of the join ticket (guild.md §7, D154); null without a guild and from older game-servers. ranking passes it on to the
     * lobby, which counts guild exp only if the player is still a member
     */
    Long guildId;
    /** the match of a final life ({@code MATCH_END}, D171); null for every other life and from older game-servers */
    MatchPart match;
    /**
     * true for every life in a friendly guild match (a challenge): it counts for no quest and no board (D165, D174); else null. Not
     * needed to store a result
     */
    Boolean friendly;

    /** @return what is wrong with this result, or null if it can be stored */
    public String problem(Instant now) {
        String missing = missingField();
        if (missing != null) {
            return "no " + missing;
        }
        if (accountId <= 0 || node <= 0 || (killerAccountId != null && killerAccountId <= 0)) {
            return "an id isn't above 0";
        }
        if (score < 0 || earned < 0 || maxLevel < 0 || kills < 0 || botKills < 0 || shapes < 0 || gems < 0
                || activeSeconds < 0) {
            return "a number is negative";
        }
        if (roomId.isEmpty() || roomId.length() > MAX_ROOM_ID) {
            return "roomId isn't 1 to " + MAX_ROOM_ID + " characters";
        }
        if (endedAt.isBefore(startedAt)) {
            return "endedAt is before startedAt";
        }
        if (endedAt.isAfter(now.plus(FUTURE_TOLERANCE))) {
            return "endedAt is in the future";
        }
        if (endedAt.isBefore(now.minus(MAX_AGE))) {
            return "older than " + MAX_AGE.toDays() + " days";
        }
        if (Mode.ofName(mode) == null) {
            return "unknown mode " + mode;
        }
        if (EndReason.ofName(endReason) == null) {
            return "unknown endReason " + endReason;
        }
        if (itemsUsed != null) {
            if (itemsUsed.size() > MAX_ITEM_KINDS) {
                return "itemsUsed: more than " + MAX_ITEM_KINDS + " kinds";
            }
            for (Map.Entry<String, Integer> e : itemsUsed.entrySet()) {
                if (e.getKey() == null || e.getKey().isEmpty() || e.getKey().length() > MAX_ITEM_CODE || e.getValue() == null
                        || e.getValue() < 1 || e.getValue() > MAX_ITEM_COUNT) {
                    return "itemsUsed: a code of 1 to " + MAX_ITEM_CODE + " characters and 1 to " + MAX_ITEM_COUNT + " uses";
                }
            }
        }
        if (guildId != null && guildId <= 0) {
            return "guildId: above 0, or none";
        }
        if (EndReason.MATCH_END.name().equals(endReason) != (match != null)) {
            return "a match part with endReason MATCH_END, and only then";
        }
        String matchProblem = match == null ? null : match.problem();
        if (matchProblem != null) {
            return "match: " + matchProblem;
        }
        return null;
    }

    /**
     * The final life of a player who was dead or waited for the next match when it ended (D171): no life was played, only its match
     * part counts. A played life always has a level of at least 1. (This and the next ones aren't getters: they aren't in the JSON.)
     */
    public boolean emptyFinal() {
        return match != null && maxLevel != null && maxLevel == 0;
    }

    /** A final life that pays a win: in a counted match, active long enough, on the winning team. */
    public boolean qualifiedWin() {
        return match != null && Boolean.TRUE.equals(match.getQualified()) && Boolean.TRUE.equals(match.getWon());
    }

    /** A life in a friendly guild match. */
    public boolean friendlyMatch() {
        return Boolean.TRUE.equals(friendly);
    }

    private String missingField() {
        Object[] values = {lifeId, accountId, mode, node, roomId, startedAt, endedAt, score, earned, maxLevel, kills, botKills,
                shapes, gems, activeSeconds, endReason};
        String[] names = {"lifeId", "accountId", "mode", "node", "roomId", "startedAt", "endedAt", "score", "earned", "maxLevel",
                "kills", "botKills", "shapes", "gems", "activeSeconds", "endReason"};
        for (int i = 0; i < values.length; i++) {
            if (values[i] == null) {
                return names[i];
            }
        }
        return null;
    }
}
