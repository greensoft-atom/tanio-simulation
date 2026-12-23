package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.result.EndReason;
import io.tanio.game.result.LifeResult;
import io.tanio.game.result.MatchPart;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Tank;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * A room of Tag (game-modes.md §10, D166, D176): free play until the room has 6 connected humans, then the teams are dealt evenly
 * and the match runs; a tank killed by the other team is on the killer's team at once; one team with every player wins (GOAL), at
 * 10 min the larger team (TIME). A player wins or loses with its first team of the match.
 */
class TagRoomTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final int T = Protocol.TICK_RATE;
    private static final ModeRules RULES = SimKit.DATA.mode(Mode.TAG);

    private final RoomKit kit = new RoomKit();
    private final Map<Long, FakeConnection> connections = new LinkedHashMap<>();
    /** The team of each account when the match started. */
    private final Map<Long, Integer> first = new LinkedHashMap<>();

    TagRoomTest() {
        kit.mode = Mode.TAG;
    }

    @Test
    void freePlayUntilSixHumansThenTheTeamsAreDealtEvenlyIntoTheirSpawnAreas() {
        Room room = kit.newRoom(1L);
        for (long account = 2; account <= 6; account++) {
            kit.reserve(room.id(), account);
        }
        for (long account = 1; account <= 5; account++) {
            connections.put(account, kit.join(account, room));
        }
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.WAITING);
        Tank one = kit.tankOf(room, 1);
        Tank two = kit.tankOf(room, 2);
        assertThat(one.team).as("the smaller team, as in 2 Teams").isEqualTo(BLUE);
        assertThat(two.team).isEqualTo(RED);
        killWithBullets(room, one, two);
        kit.ticks(1);
        assertThat(two.team).as("no tag in free play").isEqualTo(RED);
        room.command(connections.get(2L), 2L, new ClientMessage.Respawn());
        kit.ticks(1);
        assertThat(kit.results).as("free play has normal lives").anyMatch(r -> r.getEndReason().equals(EndReason.KILLED.name()));

        connections.put(6L, kit.join(6L, room));
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(connections.get(1L).model.modeState.getTeams()).as("connected humans and players of each team")
                .containsExactly(new RoomMessages.TeamState(BLUE, 3, 3), new RoomMessages.TeamState(RED, 3, 3));
        List<Tank> byLevel = new ArrayList<>();
        for (long account = 1; account <= 6; account++) {
            Tank tank = kit.tankOf(room, account);
            assertThat(tank.alive && tank.level == 1).isTrue();
            assertThat(RULES.getTeams().base(tank.team).contains(tank.x, tank.z)).as("in the spawn area of its team").isTrue();
            byLevel.add(tank);
        }
        for (FakeConnection c : connections.values()) {
            for (Tank tank : byLevel) {
                assertThat(c.model.teams.get(tank.id)).as("TeamChange or the roster told everybody").isEqualTo(tank.team);
            }
        }
        assertThat(byLevel.stream().filter(t -> t.team == BLUE)).hasSize(3);
    }

    @Test
    void aTankKilledByTheOtherTeamJoinsItAndTheMatchEndsWhenOneTeamHasEveryPlayer() {
        Room room = sixPlayers();
        play(room, RULES.getMatch().getMinActiveSeconds() + 1);
        Tank shooter = tanksOf(room, BLUE).get(0);
        List<Tank> reds = tanksOf(room, RED);

        Tank victim = reds.get(0);
        long tick = room.world().tick;
        room.world().mines.add(victim, victim.x + 3, victim.z, tick, tick + 90L * T);
        killWithBullets(room, shooter, victim);
        assertThat(victim.team).as("tagged: on the killer's team at once").isEqualTo(BLUE);
        assertThat(room.world().mines.countOf(victim)).as("with its new team they would hurt its old teammates").isZero();
        for (FakeConnection c : connections.values()) {
            assertThat(c.model.teams.get(victim.id)).isEqualTo(BLUE);
        }
        assertThat(finalOrKilled(victim.accountId(), EndReason.KILLED).getTeam()).as("the life was Red").isEqualTo(RED);
        room.command(connections.get(victim.accountId()), victim.accountId(), new ClientMessage.Respawn());
        kit.ticks(1);
        assertThat(victim.alive).isTrue();
        assertThat(RULES.getTeams().base(BLUE).contains(victim.x, victim.z)).as("its next life starts with Blue").isTrue();
        assertThat(connections.get(1L).model.modeState.getTeams())
                .containsExactly(new RoomMessages.TeamState(BLUE, 4, 4), new RoomMessages.TeamState(RED, 2, 2));

        killWithBullets(room, victim, reds.get(1)); // a tagged tank tags too
        assertThat(reds.get(1).team).isEqualTo(BLUE);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        killWithBullets(room, shooter, reds.get(2));
        kit.ticks(1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        assertThat(connections.get(1L).model.modeState.getLastWinner()).isEqualTo(BLUE);
        for (long account = 1; account <= 6; account++) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo("GOAL");
            assertThat(part.getWinner()).isEqualTo(BLUE);
            assertThat(part.getCounted()).isTrue();
            assertThat(part.getTeam()).as("the first team of the match").isEqualTo(first.get(account));
            assertThat(part.getWon()).as("a tagged player doesn't win with its new team").isEqualTo(first.get(account) == BLUE);
            assertThat(part.getQualified()).isTrue();
        }
        assertThat(finalLife(shooter.accountId()).getMatch().getKills()).isEqualTo(2);
        assertThat(finalLife(victim.accountId()).getMatch().getKills()).as("its kills for Blue count in its books").isEqualTo(1);

        for (long account = 7; account <= 9; account++) {
            assertThat(kit.reserve(room.id(), account).getTeam()).as("held on the empty team").isEqualTo(RED);
        }
        play(room, RULES.getMatch().getIntermissionSeconds());
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        for (long account = 7; account <= 9; account++) {
            connections.put(account, kit.join(account, room));
        }
        assertThat(Math.abs(tanksOf(room, BLUE).size() - tanksOf(room, RED).size())).as("after the deal a held seat takes the smaller team")
                .isLessThanOrEqualTo(1);
    }

    @Test
    void aPlayerOnATeamThatTagsFilledOverItsSeatsGetsBackToItsTank() {
        Room room = kit.newRoom(1L);
        for (long account = 2; account <= 12; account++) {
            kit.reserve(room.id(), account);
        }
        for (long account = 1; account <= 12; account++) {
            connections.put(account, kit.join(account, room));
        }
        for (long account = 1; account <= 11; account++) {
            kit.tankOf(room, account).team = BLUE;
        }
        Reservation back = kit.reserve(room.id(), 1L);
        assertThat(back.isHeld()).as("11 on Blue, 10 seats: %s", back.getProblem()).isTrue();
        assertThat(back.getTeam()).isEqualTo(BLUE);
        assertThat(kit.reserve(room.id(), 13L).getTeam()).as("a new player: the smaller team").isEqualTo(RED);
    }

    @Test
    void atTheTimeLimitTheLargerTeamWinsAndTheNextMatchDealsTheTeamsAgain() {
        Room room = sixPlayers();
        Tank victim = tanksOf(room, RED).get(0);
        killWithBullets(room, tanksOf(room, BLUE).get(0), victim);
        room.command(connections.get(victim.accountId()), victim.accountId(), new ClientMessage.Respawn());
        play(room, connections.get(1L).model.modeState.getSecondsLeft() - 1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        play(room, 2);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        for (long account = 1; account <= 6; account++) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo("TIME");
            assertThat(part.getWinner()).as("4 against 2").isEqualTo(BLUE);
            assertThat(part.getWon()).isEqualTo(first.get(account) == BLUE);
        }

        for (long account = 1; account <= 6; account++) {
            kit.tankOf(room, account).level = 10 * (int) account; // the levels at the end of the match
        }
        play(room, RULES.getMatch().getIntermissionSeconds());
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        int[] dealt = new int[7];
        for (long account = 1; account <= 6; account++) {
            dealt[(int) account] = kit.tankOf(room, account).team;
        }
        assertThat(dealt).as("by level, the highest first: Blue, Red, Red, Blue, Blue, Red").containsExactly(0, RED, BLUE, BLUE, RED, RED,
                BLUE);
        assertThat(connections.get(1L).model.modeState.getTeams()).as("dealt again")
                .containsExactly(new RoomMessages.TeamState(BLUE, 3, 3), new RoomMessages.TeamState(RED, 3, 3));
        for (long account = 1; account <= 6; account++) {
            Tank tank = kit.tankOf(room, account);
            assertThat(RULES.getTeams().base(tank.team).contains(tank.x, tank.z)).isTrue();
            assertThat(connections.get(1L).model.teams.get(tank.id)).isEqualTo(tank.team);
        }
    }

    @Test
    void theBasesDontDefendAndAMatchWithTooFewHumansForHalfOfItDoesntCount() {
        Room room = sixPlayers();
        Tank red = tanksOf(room, RED).get(0);
        ModeRules.Base blueBase = RULES.getTeams().base(BLUE);
        place(red, (blueBase.getMinX() + blueBase.getMaxX()) / 2, (blueBase.getMinZ() + blueBase.getMaxZ()) / 2);
        red.protectedNow = false;
        double health = red.health;
        kit.ticks(2 * T);
        assertThat(red.health).as("no base defense in Tag").isGreaterThanOrEqualTo(health);

        long blueLeaver = tanksOf(room, BLUE).get(2).accountId();
        long redLeaver = tanksOf(room, RED).get(2).accountId();
        for (long account : new long[] {blueLeaver, redLeaver}) {
            room.command(connections.get(account), account, new ClientMessage.Leave());
            connections.remove(account);
        }
        kit.ticks(1);
        play(room, 20);
        Tank shooter = tanksOf(room, BLUE).get(0);
        for (Tank victim : tanksOf(room, RED)) {
            killWithBullets(room, shooter, victim);
        }
        kit.ticks(1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        MatchPart part = finalLife(shooter.accountId()).getMatch();
        assertThat(part.getEndReason()).isEqualTo("GOAL");
        assertThat(part.getCounted()).as("6 humans for 2 of 22 s").isFalse();
        assertThat(part.getWon()).isTrue();
        assertThat(part.getQualified()).isFalse();
    }

    // ----------------------------------------------------------------

    /** Accounts 1 to 6; the 6th join starts the match and deals the teams. */
    private Room sixPlayers() {
        Room room = kit.newRoom(1L);
        for (long account = 2; account <= 6; account++) {
            kit.reserve(room.id(), account);
        }
        for (long account = 1; account <= 6; account++) {
            connections.put(account, kit.join(account, room));
        }
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        for (long account = 1; account <= 6; account++) {
            first.put(account, kit.tankOf(room, account).team);
        }
        return room;
    }

    /** The tanks of the team now, by account. */
    private List<Tank> tanksOf(Room room, int team) {
        List<Tank> list = new ArrayList<>();
        for (long account : connections.keySet()) {
            Tank tank = kit.tankOf(room, account);
            if (tank != null && tank.team == team) {
                list.add(tank);
            }
        }
        return list;
    }

    /** Every player in the room turns its gun once a second (so it isn't idle), for that many seconds. */
    private void play(Room room, int seconds) {
        for (int s = 0; s < seconds; s++) {
            for (Map.Entry<Long, FakeConnection> e : connections.entrySet()) {
                if (e.getValue().closeStatus < 0 && kit.tankOf(room, e.getKey()) != null) {
                    kit.input(room, e.getValue(), e.getKey(), 0, 0, (int) (room.world().tick * 997), false);
                }
            }
            kit.seconds(1);
        }
    }

    /** In the middle of the map: the shooter below the victim (health 1), firing up until it dies. */
    private void killWithBullets(Room room, Tank shooter, Tank victim) {
        place(shooter, 0, 0);
        place(victim, 0, 12);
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

    private int phase() {
        return connections.get(1L).model.modeState.getPhase();
    }

    private LifeResult finalOrKilled(long account, EndReason reason) {
        return kit.resultsOf(account).stream().filter(r -> r.getEndReason().equals(reason.name())).findFirst()
                .orElseThrow(AssertionError::new);
    }

    private LifeResult finalLife(long account) {
        List<LifeResult> finals = kit.resultsOf(account).stream().filter(r -> r.getEndReason().equals(EndReason.MATCH_END.name()))
                .collect(Collectors.toList());
        assertThat(finals).as("the final lives of %s", account).hasSize(1);
        return finals.get(0);
    }
}
