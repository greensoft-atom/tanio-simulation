package io.tanio.gameserver.match;

import io.tanio.game.data.RuleSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Value;

/**
 * The lineup of a guild match room (guild-battles.md §2, D165, D174, D183), from the reservation of the lobby: the guild match, whether
 * it is friendly, its rule set, and per side its team, guild and accounts. Only these accounts may enter the room, each on its side,
 * until the match is over; the lobby gives a starter who drops a new ticket for the same room.
 */
public final class Lineup {

    /** One side: a team of the mode, one guild, its starters. */
    @Value
    public static class Side {
        int team;
        long guildId;
        List<Long> accountIds;
    }

    private final long guildMatchId;
    private final boolean friendly;
    private final RuleSet ruleSet;
    private final List<Side> sides;
    private final Map<Long, Integer> teamOf = new HashMap<>();
    private final List<Long> accounts = new ArrayList<>();

    /** @throws IllegalArgumentException if a team or an account is twice in it (the internal API checks that first) */
    public Lineup(long guildMatchId, boolean friendly, RuleSet ruleSet, List<Side> sides) {
        this.guildMatchId = guildMatchId;
        this.friendly = friendly;
        this.ruleSet = ruleSet;
        List<Side> sorted = new ArrayList<>(sides);
        sorted.sort(Comparator.comparingInt(Side::getTeam));
        for (int i = 1; i < sorted.size(); i++) {
            if (sorted.get(i).team == sorted.get(i - 1).team) {
                throw new IllegalArgumentException("the team " + sorted.get(i).team + " has two sides");
            }
        }
        for (Side side : sorted) {
            for (Long account : side.accountIds) {
                if (teamOf.put(account, side.team) != null) {
                    throw new IllegalArgumentException("the account " + account + " is on two sides");
                }
                accounts.add(account);
            }
        }
        this.sides = Collections.unmodifiableList(sorted);
    }

    public long guildMatchId() {
        return guildMatchId;
    }

    /** A challenge (D165): nobody wins anything, so the match doesn't count. */
    public boolean isFriendly() {
        return friendly;
    }

    /** How the match is won: KILLS or DOMINATION in Guild War, CLASH in Guild Clash (the internal API checks that it fits). */
    public RuleSet ruleSet() {
        return ruleSet;
    }

    /** In the order of their teams. */
    public List<Side> sides() {
        return sides;
    }

    /** Whether the team has a side (Guild Clash may have 3 of 4). */
    public boolean hasSide(int team) {
        for (Side side : sides) {
            if (side.team == team) {
                return true;
            }
        }
        return false;
    }

    /** Every account of the lineup, side after side. */
    public List<Long> accounts() {
        return Collections.unmodifiableList(accounts);
    }

    /** @return the team of the account, 0 if it isn't on the lineup */
    public int teamOf(long account) {
        Integer team = teamOf.get(account);
        return team == null ? 0 : team;
    }

    /** The starters of the larger side: the KILLS goal and the seats are counted with it. */
    public int largestSide() {
        int most = 0;
        for (Side side : sides) {
            most = Math.max(most, side.accountIds.size());
        }
        return most;
    }

    /** At the end of the warm-up: how many of the side must be connected, this share of its starters rounded up (5: 3, 10: 6). */
    public int needed(int team, int percent) {
        for (Side side : sides) {
            if (side.team == team) {
                return (side.accountIds.size() * percent + 99) / 100;
            }
        }
        return 0;
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("guild match ").append(guildMatchId).append(friendly ? " (friendly)" : "").append(", ")
                .append(ruleSet);
        for (Side side : sides) {
            text.append(", team ").append(side.team).append(": guild ").append(side.guildId).append(' ').append(side.accountIds);
        }
        return text.toString();
    }
}
