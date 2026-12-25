package io.tanio.lobby.contest.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.tanio.common.gamedata.Reward;
import io.tanio.lobby.guild.domain.GuildTier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import lombok.Value;

/**
 * The prizes of a contest (guild-battles.md §5, §6, D184), as in contest.prizes: {"places": [10000, 7000, ...], "tiers": {"GOLD":
 * 1500, ...}, "box": {"blue": 50}, "boxDays": 14}. Blue gems for the guild's treasury by place (1st first) and, in a season, by
 * tier, added up; and an optional reward box for every player of the guild who took part, open boxDays. Every part may be missing.
 */
@Value
public class ContestPrizes {

    /** The most blue gems of one place or tier, and of the box: the limits of player-service's gifts. */
    public static final long MAX_BLUE = 1_000_000;
    public static final int MAX_PLACES = 100;
    public static final int DEFAULT_BOX_DAYS = 14;
    public static final int MAX_BOX_DAYS = 60;
    private static final int MAX_ITEMS = 1_000;
    private static final List<String> PARTS = Arrays.asList("places", "tiers", "box", "boxDays");

    /** Blue gems for place 1, 2, …; places after the list get none. */
    List<Long> places;
    /** Season only: blue gems by the tier of the season rating. */
    Map<GuildTier, Long> tiers;
    /** Null: no box. */
    Reward box;
    int boxDays;

    /** The default prizes of a season (§6): by tier Bronze 300 to Diamond 5,000; on top 10,000, 7,000, 5,000, then 2,000 to the 10th. */
    public static ContestPrizes seasonDefault() {
        Map<GuildTier, Long> tiers = new EnumMap<>(GuildTier.class);
        tiers.put(GuildTier.BRONZE, 300L);
        tiers.put(GuildTier.SILVER, 700L);
        tiers.put(GuildTier.GOLD, 1_500L);
        tiers.put(GuildTier.PLATINUM, 3_000L);
        tiers.put(GuildTier.DIAMOND, 5_000L);
        return new ContestPrizes(Arrays.asList(10_000L, 7_000L, 5_000L, 2_000L, 2_000L, 2_000L, 2_000L, 2_000L, 2_000L, 2_000L),
                Collections.unmodifiableMap(tiers), null, DEFAULT_BOX_DAYS);
    }

    /**
     * The default prizes of a tournament (§6): 10,000 and 6,000, 3,000 for each semi-final loser (both 3rd), 1,500 for each quarter-
     * final loser (5th); no box.
     */
    public static ContestPrizes tournamentDefault() {
        return new ContestPrizes(Arrays.asList(10_000L, 6_000L, 3_000L, 3_000L, 1_500L, 1_500L, 1_500L, 1_500L), Collections.emptyMap(),
                null, DEFAULT_BOX_DAYS);
    }

    /** The default prizes of a points event (§6): 5,000, 3,000, 2,000, then 1,000 to the 10th; no box. */
    public static ContestPrizes pointsDefault() {
        return new ContestPrizes(Arrays.asList(5_000L, 3_000L, 2_000L, 1_000L, 1_000L, 1_000L, 1_000L, 1_000L, 1_000L, 1_000L),
                Collections.emptyMap(), null, DEFAULT_BOX_DAYS);
    }

    /**
     * Reads and checks the format above; anything else is refused, so a typing mistake is seen when the contest is saved, not when a
     * guild gets nothing. player-service checks the box again when it makes the boxes.
     *
     * @throws IllegalArgumentException with the reason for the admin
     */
    public static ContestPrizes read(JsonNode json, ContestType type) {
        if (json == null || !json.isObject()) {
            throw new IllegalArgumentException("prizes: an object with " + PARTS);
        }
        for (Iterator<String> names = json.fieldNames(); names.hasNext();) {
            String name = names.next();
            if (!PARTS.contains(name)) {
                throw new IllegalArgumentException("prizes: '" + name + "' isn't known, only " + PARTS);
            }
        }
        List<Long> places = new ArrayList<>();
        JsonNode list = json.path("places");
        if (!list.isMissingNode() && !list.isArray()) {
            throw new IllegalArgumentException("prizes.places: a list of blue gems, 1st place first");
        }
        for (JsonNode place : list) {
            places.add(blue(place, "prizes.places"));
        }
        if (places.size() > MAX_PLACES) {
            throw new IllegalArgumentException("prizes.places: at most " + MAX_PLACES + " places");
        }
        Map<GuildTier, Long> tiers = new EnumMap<>(GuildTier.class);
        JsonNode byTier = json.path("tiers");
        if (!byTier.isMissingNode()) {
            if (type != ContestType.SEASON) {
                throw new IllegalArgumentException("prizes.tiers: only in a season");
            }
            if (!byTier.isObject()) {
                throw new IllegalArgumentException("prizes.tiers: an object of tiers " + Arrays.toString(GuildTier.values()));
            }
            for (Iterator<Map.Entry<String, JsonNode>> it = byTier.fields(); it.hasNext();) {
                Map.Entry<String, JsonNode> entry = it.next();
                GuildTier tier;
                try {
                    tier = GuildTier.valueOf(entry.getKey());
                } catch (IllegalArgumentException e) {
                    throw new IllegalArgumentException("prizes.tiers: no tier " + entry.getKey() + ", only "
                            + Arrays.toString(GuildTier.values()));
                }
                tiers.put(tier, blue(entry.getValue(), "prizes.tiers." + tier));
            }
        }
        Reward box = null;
        if (!json.path("box").isMissingNode() && !json.path("box").isNull()) {
            try {
                box = Reward.read(json.get("box"));
            } catch (IllegalStateException e) {
                throw new IllegalArgumentException("prizes.box: " + e.getMessage());
            }
            if (box.containsNothing()) {
                throw new IllegalArgumentException("prizes.box: it gives nothing. Write for example {\"blue\": 50}, or leave it out");
            }
            if (box.getBlue() > MAX_BLUE || box.getRed() > MAX_BLUE || box.getExp() > MAX_BLUE
                    || box.getItems().stream().anyMatch(i -> i.getQty() > MAX_ITEMS)) {
                throw new IllegalArgumentException("prizes.box: at most " + MAX_BLUE + " gems of each colour and exp, " + MAX_ITEMS
                        + " of an item");
            }
        }
        int boxDays = DEFAULT_BOX_DAYS;
        JsonNode days = json.path("boxDays");
        if (!days.isMissingNode()) {
            if (!days.canConvertToInt() || !days.isIntegralNumber() || days.asInt() < 1 || days.asInt() > MAX_BOX_DAYS) {
                throw new IllegalArgumentException("prizes.boxDays: 1 to " + MAX_BOX_DAYS);
            }
            boxDays = days.asInt();
        }
        return new ContestPrizes(Collections.unmodifiableList(places), Collections.unmodifiableMap(tiers), box, boxDays);
    }

    /**
     * A tournament places the losers of a round together (both semi-final losers 3rd, the quarter-final losers 5th, …), so the places
     * 3–4, 5–8, 9–16, … share the prize of their first place; another number inside a group would never be paid (D190).
     *
     * @throws IllegalArgumentException with the reason for the admin
     */
    public void checkTournamentTies() {
        for (int place = 4; place <= places.size(); place++) {
            int first = Integer.highestOneBit(place - 1) + 1;
            if (!places.get(place - 1).equals(places.get(first - 1))) {
                throw new IllegalArgumentException("prizes.places: in a tournament the places " + first + "–" + (2 * first - 2)
                        + " tie, so place " + place + " needs the prize of place " + first + " (" + places.get(first - 1) + ")");
            }
        }
    }

    /** The blue gems of a placed guild: its place's and its tier's (a season), added up. */
    public long blue(int place, GuildTier tier) {
        long byPlace = place >= 1 && place <= places.size() ? places.get(place - 1) : 0;
        return byPlace + (tier == null ? 0 : tiers.getOrDefault(tier, 0L));
    }

    public JsonNode toJson() {
        ObjectNode json = JsonNodeFactory.instance.objectNode();
        places.forEach(json.putArray("places")::add);
        if (!tiers.isEmpty()) {
            ObjectNode byTier = json.putObject("tiers");
            tiers.forEach((tier, blue) -> byTier.put(tier.name(), blue));
        }
        if (box != null) {
            json.set("box", box.toJson());
            json.put("boxDays", boxDays);
        }
        return json;
    }

    private static long blue(JsonNode value, String where) {
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.asLong() < 0 || value.asLong() > MAX_BLUE) {
            throw new IllegalArgumentException(where + ": blue gems, a whole number from 0 to " + MAX_BLUE);
        }
        return value.asLong();
    }
}
