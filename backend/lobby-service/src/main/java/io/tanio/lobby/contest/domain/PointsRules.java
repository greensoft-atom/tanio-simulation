package io.tanio.lobby.contest.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import lombok.Value;

/**
 * The rules of a points event (guild-battles.md §5.2, D185) in contest.rules: {"modes": ["TEAMS2", "DOMINATION"], "perKill": 10,
 * "perWin": 50, "perThousandScore": 1, "topMembers": 10}. A life counts kills × perKill + (a qualified win ? perWin : 0) + score /
 * 1000 × perThousandScore; a guild's points are the sum of its topMembers best members.
 */
@Value
public class PointsRules {

    /** The modes that give guild exp: guild mates can't feed each other kills there, and the guild modes have their own rules. */
    public static final List<String> MODES = Collections.unmodifiableList(Arrays.asList("TEAMS2", "TEAMS4", "TAG", "DOMINATION"));
    public static final int DEFAULT_TOP_MEMBERS = 10;
    public static final int MAX_POINTS = 10_000;
    /** The most points of one life; a real life stays far below. */
    public static final long MAX_LIFE_POINTS = 1_000_000_000L;
    private static final long MAX_SCORE = 1_000_000_000_000L;
    private static final List<String> PARTS = Arrays.asList("modes", "perKill", "perWin", "perThousandScore", "topMembers");

    List<String> modes;
    int perKill;
    int perWin;
    int perThousandScore;
    int topMembers;

    /**
     * Reads and checks the format above: at least one mode of {@link #MODES}, each number 0 to 10,000 and not all 0, topMembers 1 to
     * 50 (10 when left out). Anything else is refused, so a typing mistake is seen when the contest is saved.
     *
     * @throws IllegalArgumentException with the reason for the admin
     */
    public static PointsRules read(JsonNode json) {
        if (json == null || !json.isObject()) {
            throw new IllegalArgumentException("rules: an object with " + PARTS);
        }
        for (Iterator<String> names = json.fieldNames(); names.hasNext();) {
            String name = names.next();
            if (!PARTS.contains(name)) {
                throw new IllegalArgumentException("rules: '" + name + "' isn't known, only " + PARTS);
            }
        }
        JsonNode list = json.path("modes");
        List<String> modes = new ArrayList<>();
        if (list.isArray()) {
            for (JsonNode mode : list) {
                if (!mode.isTextual() || !MODES.contains(mode.asText())) {
                    throw new IllegalArgumentException("rules.modes: only " + MODES + ", not " + mode);
                }
                if (!modes.contains(mode.asText())) {
                    modes.add(mode.asText());
                }
            }
        }
        if (modes.isEmpty()) {
            throw new IllegalArgumentException("rules.modes: a list of at least one of " + MODES);
        }
        int perKill = number(json, "perKill", 0, MAX_POINTS, 0);
        int perWin = number(json, "perWin", 0, MAX_POINTS, 0);
        int perThousandScore = number(json, "perThousandScore", 0, MAX_POINTS, 0);
        if (perKill == 0 && perWin == 0 && perThousandScore == 0) {
            throw new IllegalArgumentException("rules: perKill, perWin and perThousandScore are all 0, so nothing would count");
        }
        int topMembers = number(json, "topMembers", 1, 50, DEFAULT_TOP_MEMBERS);
        return new PointsRules(Collections.unmodifiableList(modes), perKill, perWin, perThousandScore, topMembers);
    }

    /** The points of one life; never below 0, at most {@link #MAX_LIFE_POINTS} (a wrong score can't make a sum overflow). */
    public long pointsOf(int kills, boolean qualifiedWin, long score) {
        long byKills = (long) Math.max(0, kills) * perKill;
        long byScore = Math.min(Math.max(0, score), MAX_SCORE) / 1000 * perThousandScore;
        return Math.min(MAX_LIFE_POINTS, byKills + (qualifiedWin ? perWin : 0) + byScore);
    }

    public boolean counts(String mode) {
        return modes.contains(mode);
    }

    public JsonNode toJson() {
        ObjectNode json = JsonNodeFactory.instance.objectNode();
        modes.forEach(json.putArray("modes")::add);
        json.put("perKill", perKill);
        json.put("perWin", perWin);
        json.put("perThousandScore", perThousandScore);
        json.put("topMembers", topMembers);
        return json;
    }

    private static int number(JsonNode json, String name, int min, int max, int missing) {
        JsonNode value = json.path(name);
        if (value.isMissingNode()) {
            return missing;
        }
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.asInt() < min || value.asInt() > max) {
            throw new IllegalArgumentException("rules." + name + ": a whole number from " + min + " to " + max);
        }
        return value.asInt();
    }
}
