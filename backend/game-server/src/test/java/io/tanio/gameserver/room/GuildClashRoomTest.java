package io.tanio.gameserver.room;

import static java.util.Arrays.asList;
import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.data.RuleSet;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.result.EndReason;
import io.tanio.game.result.LifeResult;
import io.tanio.game.result.MatchEnd;
import io.tanio.game.result.MatchPart;
import io.tanio.gameserver.match.Lineup;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Tank;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Guild Clash rooms (guild-battles.md §2, game-modes.md §12, D178): 3 or 4 guilds of a closed room on the map of 4 Teams, points
 * for kills and for holding the centre, the first to the goal wins, a side without players is out, and every final life has the
 * place and the points of its side.
 */
class GuildClashRoomTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final int GREEN = Codes.TEAM_GREEN;
    private static final int PURPLE = Codes.TEAM_PURPLE;
    private static final ModeRules RULES = SimKit.DATA.mode(Mode.GUILD_CLASH);
    private static final int WARM_UP = RULES.getGuildMatch().getWarmUpSeconds();
    private static final int GOAL = RULES.getClash().getGoal();
    private static final int SECONDS_PER_POINT = RULES.getClash().getSecondsPerPoint();
    private static final int FORFEIT = RULES.getMatch().getForfeitSeconds();

    private final RoomKit kit = new RoomKit();
    private final Map<Long, FakeConnection> connections = new LinkedHashMap<>();
    private final Map<Long, Room> roomOf = new LinkedHashMap<>();

    GuildClashRoomTest() {
        kit.mode = Mode.GUILD_CLASH;
    }

    @Test
    void threeGuildsLeaveTheFourthTeamEmptyTheFirstToTheGoalWinsAndEverySideHasItsPlace() {
        Room room = kit.newGuildMatch(lineup(90, asList(1L, 2L), asList(3L), null, asList(4L)));
        join(room, 1, 4);
        assertThat(kit.tankOf(room, 4).team).isEqualTo(PURPLE);
        play(WARM_UP);

        RoomMessages.ModeState state = state(1);
        assertThat(state.getPhase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(state.getTeams()).as("no Green: 3 sides").extracting(RoomMessages.TeamState::getTeam)
                .containsExactly(BLUE, RED, PURPLE);
        assertThat(state.getGoal()).isEqualTo(GOAL);
        assertThat(state.getDominators()).hasSize(1);
        Tank centre = centre(room);
        assertThat(centre.x == 0 && centre.z == 0 && centre.team == Codes.TEAM_NONE).isTrue();

        centre.team = BLUE; // as if Blue had taken it
        play(SECONDS_PER_POINT);
        killWithBullets(room, kit.tankOf(room, 3), kit.tankOf(room, 4));
        kit.ticks(1);
        assertThat(state(1).getTeams()).extracting(RoomMessages.TeamState::getScore).as("Blue 1 for holding, Red 1 for the kill")
                .containsExactly(1, 1, 0);

        play((GOAL - 1) * SECONDS_PER_POINT);
        RoomMessages.ModeState end = state(1);
        assertThat(end.getPhase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        assertThat(end.getLastWinner()).isEqualTo(BLUE);
        assertThat(end.getTeams()).extracting(RoomMessages.TeamState::getScore).containsExactly(GOAL, 1, 0);
        for (long account : asList(1L, 2L)) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo(MatchEnd.GOAL.name());
            assertThat(part.getWon() && part.getCounted()).isTrue();
            assertThat(part.getPlace()).isEqualTo(1);
            assertThat(part.getTeamScore()).isEqualTo(GOAL);
            assertThat(part.getGuildMatchId()).isEqualTo(90L);
            assertThat(part.getPlayers()).isEqualTo(4);
        }
        MatchPart red = finalLife(3).getMatch();
        assertThat(red.getWon()).isFalse();
        assertThat(red.getPlace()).isEqualTo(2);
        assertThat(red.getTeamScore()).isEqualTo(1);
        MatchPart purple = finalLife(4).getMatch();
        assertThat(kit.tankOf(room, 4)).as("an empty final life: dead since the kill").isNull();
        assertThat(purple.getPlace()).isEqualTo(3);
        assertThat(purple.getTeamScore()).isZero();
        assertThat(kit.results).allMatch(r -> r.problem(kit.clock.instant()) == null);
    }

    @Test
    void aSideAloneAtTheEndOfTheWarmUpWinsByForfeitAndTheSidesShortOfPlayersShareTheNextPlace() {
        Room room = kit.newGuildMatch(lineup(91, asList(1L, 2L), asList(3L, 4L), asList(5L, 6L), asList(7L)));
        join(room, 1, 3); // Blue 2 of 2, Red 1 of 2: too few
        join(room, 5, 5); // Green 1 of 2; Purple doesn't come
        play(WARM_UP);

        MatchPart blue = finalLife(1).getMatch();
        assertThat(blue.getEndReason()).isEqualTo(MatchEnd.FORFEIT.name());
        assertThat(blue.getWon() && blue.getCounted()).isTrue();
        assertThat(blue.getPlace()).isEqualTo(1);
        for (long account : asList(3L, 5L)) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getWon()).isFalse();
            assertThat(part.getPlace()).as("Red and Green, 0 points each").isEqualTo(2);
            assertThat(part.getTeamScore()).isZero();
        }
        assertThat(kit.resultsOf(7)).isEmpty();
        assertThat(kit.results).allMatch(r -> r.problem(kit.clock.instant()) == null);

        Room drained = kit.newGuildMatch(lineup(92, asList(11L), asList(12L), asList(13L), null));
        join(drained, 11, 11);
        drained.stop(EndReason.DRAIN, Codes.Kick.SERVER_STOP);
        kit.ticks(1);
        MatchPart part = finalLife(11).getMatch();
        assertThat(part.getEndReason()).isEqualTo(MatchEnd.DRAIN.name());
        assertThat(part.getPlace()).as("no places in a void match").isNull();
        assertThat(part.getTeamScore()).isNull();
    }

    @Test
    void aSideWithoutPlayersIsOutKeepsItsPointsLosesTheCentreAndTheLastSideStillInWins() {
        Room room = kit.newGuildMatch(lineup(93, asList(1L), asList(2L), asList(3L), null));
        join(room, 1, 3);
        play(WARM_UP);
        Tank centre = centre(room);
        centre.team = BLUE;
        play(2 * SECONDS_PER_POINT);
        leave(1);
        play(FORFEIT + 1);
        assertThat(centre.team).as("Blue is out: the centre is neutral again").isEqualTo(Codes.TEAM_NONE);
        int bluePoints = score(2, BLUE);
        assertThat(bluePoints).as("it held the centre until it was out").isBetween(1 + FORFEIT / SECONDS_PER_POINT,
                3 + FORFEIT / SECONDS_PER_POINT);
        assertThat(state(2).getPhase()).as("Red and Green play on").isEqualTo(RoomMessages.ModeState.RUNNING);
        centre.team = BLUE;
        play(2 * SECONDS_PER_POINT);
        assertThat(centre.team).isEqualTo(Codes.TEAM_NONE);
        assertThat(score(2, BLUE)).as("no more points").isEqualTo(bluePoints);

        killWithBullets(room, kit.tankOf(room, 2), kit.tankOf(room, 3));
        leave(3);
        play(FORFEIT + 1);
        MatchPart red = finalLife(2).getMatch();
        assertThat(red.getEndReason()).isEqualTo(MatchEnd.FORFEIT.name());
        assertThat(red.getWinner()).isEqualTo(RED);
        assertThat(red.getPlace()).isEqualTo(1);
        assertThat(red.getTeamScore()).isEqualTo(1);
        MatchPart blue = left(1).getMatch();
        assertThat(blue.getPlace()).as("out like Green, with more points").isEqualTo(2);
        assertThat(blue.getTeamScore()).isEqualTo(bluePoints);
        MatchPart green = left(3).getMatch();
        assertThat(green.getPlace()).as("out in the tick of the forfeit, all the same").isEqualTo(3);
        assertThat(kit.results).allMatch(r -> r.problem(kit.clock.instant()) == null);
    }

    @Test
    void everySideGoneIsVoidWithoutPlacesAndADrawAtTheTimeLimitPutsEverySideFirst() {
        Room gone = kit.newGuildMatch(lineup(94, asList(1L), asList(2L), asList(3L), null));
        join(gone, 1, 3);
        Room draw = kit.newGuildMatch(lineup(95, asList(11L), asList(12L), asList(13L), asList(14L)));
        join(draw, 11, 14);
        play(WARM_UP);
        for (long account = 1; account <= 3; account++) { // in one tick: else the last one to leave would win by forfeit
            gone.command(connections.get(account), account, new ClientMessage.Leave());
        }
        play(RULES.getMatch().getTimeLimitSeconds());

        for (long account = 1; account <= 3; account++) {
            MatchPart part = left(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo(MatchEnd.VOID.name());
            assertThat(part.getPlace()).isNull();
            assertThat(part.getTeamScore()).isNull();
        }
        for (long account = 11; account <= 14; account++) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo(MatchEnd.TIME.name());
            assertThat(part.getWinner()).isZero();
            assertThat(part.getWon()).isNull();
            assertThat(part.getPlace()).as("0 points each").isEqualTo(1);
        }
        assertThat(kit.results).allMatch(r -> r.problem(kit.clock.instant()) == null);
    }

    // ----------------------------------------------------------------

    /** Blue, Red, Green and Purple: null for a team without a side. */
    private static Lineup lineup(long guildMatchId, List<Long> blue, List<Long> red, List<Long> green, List<Long> purple) {
        List<Lineup.Side> sides = new ArrayList<>();
        List<List<Long>> teams = asList(blue, red, green, purple);
        for (int i = 0; i < teams.size(); i++) {
            if (teams.get(i) != null) {
                sides.add(new Lineup.Side(i + 1, 501 + i, teams.get(i)));
            }
        }
        return new Lineup(guildMatchId, false, RuleSet.CLASH, sides);
    }

    private void join(Room room, long from, long to) {
        for (long account = from; account <= to; account++) {
            connections.put(account, kit.join(account, room));
            roomOf.put(account, room);
        }
    }

    private void leave(long account) {
        roomOf.get(account).command(connections.get(account), account, new ClientMessage.Leave());
        kit.ticks(1);
    }

    /** Every connected player turns its gun once a second, for that many seconds, so it isn't idle (as in GuildWarRoomTest). */
    private void play(int seconds) {
        for (int s = 0; s < seconds; s++) {
            for (Map.Entry<Long, FakeConnection> e : connections.entrySet()) {
                Room room = roomOf.get(e.getKey());
                if (e.getValue().closeStatus < 0 && kit.tankOf(room, e.getKey()) != null) {
                    kit.input(room, e.getValue(), e.getKey(), 0, 0, (int) (room.world().tick * 997), false);
                }
            }
            kit.seconds(1);
        }
    }

    private RoomMessages.ModeState state(long account) {
        return connections.get(account).model.modeState;
    }

    private int score(long account, int team) {
        return state(account).getTeams().stream().filter(t -> t.getTeam() == team).findFirst()
                .orElseThrow(IllegalStateException::new).getScore();
    }

    private static Tank centre(Room room) {
        for (int i = 0; i < room.world().tankIds.size(); i++) {
            Tank tank = room.world().tanks[room.world().tankIds.get(i)];
            if (tank.dominator) {
                return tank;
            }
        }
        throw new IllegalStateException("no centre");
    }

    /** Away from the centre and the bases: the shooter below the victim (health 1), firing up until it dies. */
    private void killWithBullets(Room room, Tank shooter, Tank victim) {
        place(shooter, 100, 0);
        place(victim, 100, 12);
        victim.protectedNow = false;
        victim.health = 1;
        for (int i = 0; i < 60 && victim.alive; i++) {
            kit.input(room, connections.get(shooter.accountId()), shooter.accountId(), 0, 0, 0, true);
            kit.ticks(1);
        }
        assertThat(victim.alive).as("the victim died").isFalse();
    }

    private static void place(Tank tank, double x, double z) {
        tank.x = x;
        tank.z = z;
        tank.prevX = x;
        tank.prevZ = z;
        tank.vx = 0;
        tank.vz = 0;
    }

    private LifeResult finalLife(long account) {
        List<LifeResult> finals = kit.resultsOf(account).stream().filter(r -> r.getEndReason().equals(EndReason.MATCH_END.name()))
                .collect(Collectors.toList());
        assertThat(finals).as("the final lives of %s", account).hasSize(1);
        return finals.get(0);
    }

    /** The final life of a player who left during the match: an empty one at its end, without qualification. */
    private LifeResult left(long account) {
        LifeResult life = finalLife(account);
        assertThat(life.getMatch().getQualified()).isFalse();
        return life;
    }
}
