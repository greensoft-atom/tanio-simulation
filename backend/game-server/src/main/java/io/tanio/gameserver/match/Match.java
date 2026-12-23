package io.tanio.gameserver.match;

import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.result.MatchEnd;
import io.tanio.game.result.MatchPart;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The phases and the books of a match room (game-modes.md §8, D163, D171): WAITING (free play) until every team has enough
 * connected humans, RUNNING up to the end, perhaps OVERTIME after a tie, INTERMISSION, then the next match. A guild match room
 * (D174) has one match: WARMUP from its opening, RUNNING, perhaps OVERTIME, INTERMISSION (the end screen), then the room closes.
 * In Tag (D176) the teams change during the match: a player's books stay with its first team in the match, and the room as a whole
 * needs the humans (teams × minHumans), because the teams are dealt again at each start. Plain state; only its room changes it,
 * on the worker thread, and the room decides when (this class only counts and answers).
 */
public final class Match {

    public enum Phase {
        WAITING(RoomMessages.ModeState.WAITING),
        RUNNING(RoomMessages.ModeState.RUNNING),
        INTERMISSION(RoomMessages.ModeState.INTERMISSION),
        WARMUP(RoomMessages.ModeState.WARMUP),
        OVERTIME(RoomMessages.ModeState.OVERTIME);

        private final int code;

        Phase(int code) {
            this.code = code;
        }

        /** ModeState.phase */
        public int code() {
            return code;
        }
    }

    /** What one account did in the running match, over all its lives. */
    static final class Entry {
        int team;
        int kills;
        long score;
        long activeTicks;
    }

    private final ModeRules.Match rules;
    private final int teams;
    private final long timeLimitTicks;
    private final long intermissionTicks;
    private final long forfeitTicks;
    private final long minActiveTicks;
    private final long overtimeTicks;
    /** 0 outside guild matches */
    private final long warmUpTicks;
    /** null outside guild matches */
    private final Long guildMatchId;
    /** Tag: the books keep the first team of an account, and the humans are counted for the whole room (in enoughTicks[0]). */
    private final boolean changingTeams;

    private Phase phase = Phase.WAITING;
    private long phaseStartTick;
    private UUID matchId;
    private Instant startedAt;
    private long runningTicks;
    /** per team id: ticks of the match with at least minHumans connected humans */
    private final long[] enoughTicks;
    /** per team id: the last tick of the match with a connected human */
    private final long[] lastHumanTick;
    /** per team id: it gave up in this match (no connected human for forfeitSeconds), for good */
    private final boolean[] out;
    private final Map<Long, Entry> entries = new HashMap<>();
    private int lastWinner;

    public Match(ModeRules.Match rules, int teams) {
        this(rules, teams, false, 0, null, true);
    }

    /** @param changingTeams Tag (D176): tanks change their team during a match */
    public Match(ModeRules.Match rules, int teams, boolean changingTeams) {
        this(rules, teams, changingTeams, 0, null, true);
    }

    /**
     * A match of an open room.
     *
     * @param changingTeams Tag (D176): tanks change their team during a match
     * @param overtime      whether the overtime of the file plays after a tie ({@code MatchGoal.overtime})
     */
    public Match(ModeRules.Match rules, int teams, boolean changingTeams, boolean overtime) {
        this(rules, teams, changingTeams, 0, null, overtime);
    }

    /**
     * A guild match (D174): its warm-up and the id of the lobby, which every final life carries.
     *
     * @param overtime whether the overtime of the file plays after a tie (not in the DOMINATION rule set, D183)
     */
    public Match(ModeRules.Match rules, int teams, int warmUpSeconds, Long guildMatchId, boolean overtime) {
        this(rules, teams, false, warmUpSeconds, guildMatchId, overtime);
    }

    private Match(ModeRules.Match rules, int teams, boolean changingTeams, int warmUpSeconds, Long guildMatchId, boolean overtime) {
        this.rules = rules;
        this.teams = teams;
        this.timeLimitTicks = (long) rules.getTimeLimitSeconds() * Protocol.TICK_RATE;
        this.intermissionTicks = (long) rules.getIntermissionSeconds() * Protocol.TICK_RATE;
        this.forfeitTicks = (long) rules.getForfeitSeconds() * Protocol.TICK_RATE;
        this.minActiveTicks = (long) rules.getMinActiveSeconds() * Protocol.TICK_RATE;
        this.overtimeTicks = overtime ? (long) rules.getOvertimeSeconds() * Protocol.TICK_RATE : 0;
        this.warmUpTicks = (long) warmUpSeconds * Protocol.TICK_RATE;
        this.guildMatchId = guildMatchId;
        this.changingTeams = changingTeams;
        this.enoughTicks = new long[teams + 1];
        this.lastHumanTick = new long[teams + 1];
        this.out = new boolean[teams + 1];
    }

    public Phase phase() {
        return phase;
    }

    /** RUNNING or OVERTIME: the goal and the books count. */
    public boolean isRunning() {
        return phase == Phase.RUNNING || phase == Phase.OVERTIME;
    }

    /** WARMUP, RUNNING or OVERTIME: a match that isn't over, so a stop of the room ends it (DRAIN). */
    public boolean isOn() {
        return phase == Phase.WARMUP || isRunning();
    }

    public long phaseStartTick() {
        return phaseStartTick;
    }

    /** The running or the last match; null before the first. */
    public UUID matchId() {
        return matchId;
    }

    public int minHumans() {
        return rules.getMinHumans();
    }

    /** The winner of the last match: 0 for a draw, no winner or no match yet. */
    public int lastWinner() {
        return lastWinner;
    }

    /** RUNNING: to the time limit; OVERTIME: to its end; WARMUP: to the start; INTERMISSION: to the next match; WAITING: 0. */
    public int secondsLeft(long tick) {
        long left;
        if (phase == Phase.RUNNING) {
            left = timeLimitTicks - runningTicks;
        } else if (phase == Phase.OVERTIME) {
            left = timeLimitTicks + overtimeTicks - runningTicks;
        } else if (phase == Phase.WARMUP) {
            left = phaseStartTick + warmUpTicks - tick;
        } else if (phase == Phase.INTERMISSION) {
            left = phaseStartTick + intermissionTicks - tick;
        } else {
            left = 0;
        }
        return (int) Math.max(0, (left + Protocol.TICK_RATE - 1) / Protocol.TICK_RATE);
    }

    /** @param humans per team id: the connected humans. Tag: the room needs teams × minHumans of them, on any team. */
    public boolean enoughHumans(int[] humans) {
        if (changingTeams) {
            return total(humans) >= teams * rules.getMinHumans();
        }
        for (int team = 1; team <= teams; team++) {
            if (humans[team] < rules.getMinHumans()) {
                return false;
            }
        }
        return true;
    }

    public void start(long tick, Instant now, UUID id) {
        begin(Phase.RUNNING, tick, now, id);
    }

    /** A guild match (D174): the warm-up begins. The id and the start of the match are those of now, so its result has them. */
    public void warmUp(long tick, Instant now, UUID id) {
        begin(Phase.WARMUP, tick, now, id);
    }

    public boolean warmUpIsOver(long tick) {
        return phase == Phase.WARMUP && tick - phaseStartTick >= warmUpTicks;
    }

    /** The warm-up is over: the match runs, with the id and the start of its warm-up; its clock starts now. */
    public void play(long tick) {
        phase = Phase.RUNNING;
        phaseStartTick = tick;
        runningTicks = 0;
        Arrays.fill(enoughTicks, 0);
        Arrays.fill(lastHumanTick, tick);
        Arrays.fill(out, false);
    }

    private void begin(Phase first, long tick, Instant now, UUID id) {
        phase = first;
        phaseStartTick = tick;
        matchId = id;
        startedAt = now;
        runningTicks = 0;
        Arrays.fill(enoughTicks, 0);
        Arrays.fill(lastHumanTick, tick);
        Arrays.fill(out, false);
        entries.clear();
    }

    /** One tick of a running match. @param humans per team id: the connected humans */
    public void tick(long tick, int[] humans) {
        runningTicks++;
        if (changingTeams && total(humans) >= teams * rules.getMinHumans()) {
            enoughTicks[0]++;
        }
        for (int team = 1; team <= teams; team++) {
            if (humans[team] >= rules.getMinHumans()) {
                enoughTicks[team]++;
            }
            if (humans[team] > 0) {
                lastHumanTick[team] = tick;
            }
        }
    }

    /** The account was active in this tick of the match: alive, connected and not idle. */
    public void active(long account, int team) {
        entry(account, team).activeTicks++;
    }

    /** A life of the account ended during the match: its kills and exp count for the match. */
    public void lifeEnded(long account, int team, int kills, long earned) {
        Entry e = entry(account, team);
        e.kills += kills;
        e.score += earned;
    }

    public boolean timeIsUp() {
        return runningTicks >= timeLimitTicks;
    }

    /**
     * The time is up with a tie: whether the match goes on in overtime, where the next lead wins (D174). The overtime begins now if
     * it hasn't; false without one (overtimeSeconds 0) or when it is over: then the match is a draw.
     */
    public boolean goesOnInOvertime(long tick) {
        if (overtimeTicks == 0 || runningTicks >= timeLimitTicks + overtimeTicks) {
            return false;
        }
        if (phase == Phase.RUNNING) {
            phase = Phase.OVERTIME;
            phaseStartTick = tick;
        }
        return true;
    }

    /**
     * Teams that give up: no connected human for forfeitSeconds; a team that gave up stays out of this match, also if its players
     * come back (in Guild Clash it gets no more points, D178). The match ends when all teams but one (or all) are out. The empty team
     * of a Guild Clash of 3 guilds has no human from the start, so it is out first and never wins by forfeit.
     *
     * @return −1 if the match goes on, else the winner: the one team left, or 0 if none is
     */
    public int forfeitWinner(long tick) {
        int left = 0;
        int winner = 0;
        for (int team = 1; team <= teams; team++) {
            out[team] |= tick - lastHumanTick[team] >= forfeitTicks;
            if (!out[team]) {
                left++;
                winner = team;
            }
        }
        return left <= 1 ? (left == 1 ? winner : 0) : -1;
    }

    /** Whether the team gave up in this match ({@link #forfeitWinner}). */
    public boolean isOut(int team) {
        return team >= 1 && team <= teams && out[team];
    }

    /** Every team had at least minHumans connected humans for at least half of the match; in Tag the room had teams × minHumans. */
    public boolean counted() {
        if (runningTicks == 0) {
            return false;
        }
        if (changingTeams) {
            return enoughTicks[0] * 2 >= runningTicks;
        }
        for (int team = 1; team <= teams; team++) {
            if (enoughTicks[team] * 2 < runningTicks) {
                return false;
            }
        }
        return true;
    }

    /**
     * The match part of a final life; only the play for this team counts. In Tag the team of the part is the account's first team
     * in this match, and it wins or loses with that team: a tagged player doesn't win with its new team (D166).
     *
     * @param players the number of final lives of the match
     */
    public MatchPart partOf(long account, int team, Instant now, MatchEnd reason, int winner, boolean counted, int players) {
        Entry e = entries.get(account);
        if (e != null && changingTeams) {
            team = e.team;
        } else if (e != null && e.team != team) {
            e = null;
        }
        int kills = e == null ? 0 : e.kills;
        long score = e == null ? 0 : e.score;
        long active = e == null ? 0 : e.activeTicks;
        boolean qualified = counted && active >= minActiveTicks;
        return MatchPart.builder()
                .matchId(matchId)
                .startedAt(startedAt)
                .endedAt(now)
                .endReason(reason.name())
                .winner(winner)
                .counted(counted)
                .team(team)
                .kills(kills)
                .score(score)
                .seconds((int) (active / Protocol.TICK_RATE))
                .qualified(qualified)
                .won(winner == 0 ? null : winner == team)
                .players(players)
                .guildMatchId(guildMatchId)
                .build();
    }

    /** The account played in the running match on this team: was active or had a life end. */
    public boolean played(long account, int team) {
        Entry e = entries.get(account);
        return e != null && (changingTeams || e.team == team);
    }

    /** The match ended: the intermission begins. */
    public void end(long tick, int winner) {
        phase = Phase.INTERMISSION;
        phaseStartTick = tick;
        lastWinner = winner;
    }

    public boolean intermissionIsOver(long tick) {
        return phase == Phase.INTERMISSION && tick - phaseStartTick >= intermissionTicks;
    }

    /** After the intermission without enough humans: free play until there are. */
    public void waitForPlayers(long tick) {
        phase = Phase.WAITING;
        phaseStartTick = tick;
    }

    /**
     * The books of an account on its team. An account that comes back on the other team starts again: active time on one side must
     * not qualify it for a win of the other. In Tag the books stay with the first team, whatever team the account plays on now.
     */
    private Entry entry(long account, int team) {
        Entry e = entries.get(account);
        if (e == null || e.team != team && !changingTeams) {
            e = new Entry();
            e.team = team;
            entries.put(account, e);
        }
        return e;
    }

    private int total(int[] humans) {
        int sum = 0;
        for (int team = 1; team <= teams; team++) {
            sum += humans[team];
        }
        return sum;
    }
}
