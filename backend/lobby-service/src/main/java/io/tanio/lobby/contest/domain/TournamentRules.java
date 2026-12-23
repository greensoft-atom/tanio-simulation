package io.tanio.lobby.contest.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.tanio.game.data.Mode;
import io.tanio.game.data.RuleSet;
import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import lombok.Value;

/**
 * The rules of a tournament (guild-battles.md §5.3, D186) in contest.rules: {"playersPerSide": 5, "ruleSet": "KILLS", "statPolicy":
 * "EQUAL"}, and its times: a round every 20 minutes from the start, the final best of 3 with its games 20 minutes apart; check-in from
 * 20 to 5 minutes before the start, when the places are taken and the bracket is made.
 */
@Value
public class TournamentRules {

    public static final List<Integer> SIZES = Arrays.asList(8, 16, 32);
    public static final int MIN_GUILDS = 4;
    /** A roster: playersPerSide to playersPerSide + 3 players. */
    public static final int SUBSTITUTES = 3;
    /** Entries at most per place: as many on the waiting list as places. */
    public static final int ENTRIES_PER_PLACE = 2;
    public static final Duration ROUND = Duration.ofMinutes(20);
    public static final Duration CHECK_IN_OPENS = Duration.ofMinutes(20);
    /** The check-in closes, the places are taken and the bracket is made this long before the start. */
    public static final Duration SEATING = Duration.ofMinutes(5);
    /** Registration closes at least this long before the start. */
    public static final Duration REGISTRATION_GAP = Duration.ofMinutes(30);
    /** The final is best of 3. */
    public static final int FINAL_GAMES = 3;
    private static final List<String> PARTS = Arrays.asList("playersPerSide", "ruleSet", "statPolicy");

    int playersPerSide;
    RuleSet ruleSet;
    StatPolicy statPolicy;

    /**
     * Reads and checks the format above: playersPerSide 5 or 10 (needed), ruleSet KILLS (default) or DOMINATION, statPolicy EQUAL
     * (default) or NORMAL. Anything else is refused.
     *
     * @throws IllegalArgumentException with the reason for the admin
     */
    public static TournamentRules read(JsonNode json) {
        if (json == null || !json.isObject()) {
            throw new IllegalArgumentException("rules: an object with " + PARTS);
        }
        for (Iterator<String> names = json.fieldNames(); names.hasNext();) {
            String name = names.next();
            if (!PARTS.contains(name)) {
                throw new IllegalArgumentException("rules: '" + name + "' isn't known, only " + PARTS);
            }
        }
        JsonNode size = json.path("playersPerSide");
        if (!size.isIntegralNumber() || size.asInt() != 5 && size.asInt() != 10) {
            throw new IllegalArgumentException("rules.playersPerSide: 5 or 10");
        }
        RuleSet ruleSet = RuleSet.KILLS;
        if (!json.path("ruleSet").isMissingNode()) {
            ruleSet = Arrays.stream(RuleSet.values()).filter(r -> r.fits(Mode.GUILD_WAR) && r.name().equals(json.path("ruleSet").asText()))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("rules.ruleSet: KILLS or DOMINATION"));
        }
        StatPolicy statPolicy = StatPolicy.EQUAL;
        if (!json.path("statPolicy").isMissingNode()) {
            statPolicy = Arrays.stream(StatPolicy.values()).filter(p -> p.name().equals(json.path("statPolicy").asText())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("rules.statPolicy: EQUAL or NORMAL"));
        }
        return new TournamentRules(size.asInt(), ruleSet, statPolicy);
    }

    public JsonNode toJson() {
        ObjectNode json = JsonNodeFactory.instance.objectNode();
        json.put("playersPerSide", playersPerSide);
        json.put("ruleSet", ruleSet.name());
        json.put("statPolicy", statPolicy.name());
        return json;
    }

    /** The rounds of a bracket of this size: 3 for 8 guilds. */
    public static int rounds(int size) {
        return Integer.numberOfTrailingZeros(Integer.highestOneBit(size));
    }

    /** The time of a round (1 is the first) by the schedule; a slot may start later, after the slots before it. */
    public static Instant roundAt(Instant startsAt, int round) {
        return startsAt.plus(ROUND.multipliedBy(round - 1L));
    }

    /** The planned end: the last game of the final. */
    public static Instant plannedEnd(Instant startsAt, int size) {
        return roundAt(startsAt, rounds(size)).plus(ROUND.multipliedBy(FINAL_GAMES));
    }
}
