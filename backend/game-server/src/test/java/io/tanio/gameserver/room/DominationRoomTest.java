package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.SelfMessages;
import io.tanio.game.result.EndReason;
import io.tanio.game.result.LifeResult;
import io.tanio.game.result.MatchPart;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.view.Leaderboard;
import io.tanio.gameserver.world.Tank;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * A room of Domination (game-modes.md §8, D163, D171): free play until each team has 3 connected humans, a match of up to 15 min,
 * 15 s of intermission, the next match. The final life of every player in the room carries the match part of the result.
 */
class DominationRoomTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final int T = Protocol.TICK_RATE;
    private static final ModeRules RULES = SimKit.DATA.mode(Mode.DOMINATION);
    private static final int HOLD_ALL = RULES.getDomination().getHoldAllSeconds();

    private final RoomKit kit = new RoomKit();
    private final Map<Long, FakeConnection> connections = new LinkedHashMap<>();

    DominationRoomTest() {
        kit.mode = Mode.DOMINATION;
    }

    @Test
    void freePlayUntilEveryTeamHasThreeConnectedHumansThenTheMatchStartsForAll() {
        Room room = kit.newRoom(1L);
        for (long account = 2; account <= 6; account++) {
            kit.reserve(room.id(), account);
        }
        for (long account = 1; account <= 5; account++) {
            connections.put(account, kit.join(account, room));
        }
        FakeConnection one = connections.get(1L);
        RoomMessages.ModeState first = one.all(RoomMessages.ModeState.class).get(0);
        assertThat(first.getPhase()).as("in the Welcome packet").isEqualTo(RoomMessages.ModeState.WAITING);
        assertThat(first.getTeams()).containsExactly(new RoomMessages.TeamState(BLUE, 1, 0), new RoomMessages.TeamState(RED, 0, 0));
        kit.ticks(Leaderboard.EVERY_TICKS + 1);

        RoomMessages.ModeState waiting = one.model.modeState;
        assertThat(waiting.getPhase()).isEqualTo(RoomMessages.ModeState.WAITING);
        assertThat(waiting.getSecondsLeft()).isZero();
        assertThat(waiting.getMinHumans()).isEqualTo(3);
        assertThat(waiting.getTeams()).containsExactly(new RoomMessages.TeamState(BLUE, 3, 0), new RoomMessages.TeamState(RED, 2, 0));
        List<Integer> dominatorIds = dominators(room).stream().map(t -> t.id).collect(Collectors.toList());
        assertThat(waiting.getDominators()).extracting(RoomMessages.DominatorState::getTankId).containsExactlyElementsOf(dominatorIds);
        assertThat(waiting.getDominators()).extracting(RoomMessages.DominatorState::getTeam).containsOnly(Codes.TEAM_NONE);
        assertThat(rosterFlags(one, dominatorIds)).as("bots and dominators")
                .containsOnly(RoomMessages.RosterEntry.FLAG_BOT | RoomMessages.RosterEntry.FLAG_DOMINATOR);
        assertThat(room.status().getBots()).as("a dominator is a part of the map, not a seat").isZero();
        assertThat(room.status().getTeams()).extracting(RoomStatus.TeamCount::getBots).containsOnly(0);
        assertThat(room.status().getMatch()).as("for the admin").isEqualTo(new RoomStatus.MatchState("WAITING", 0, null, 0));
        List<RoomMessages.Leaderboard> boards = one.all(RoomMessages.Leaderboard.class);
        assertThat(boards).isNotEmpty();
        assertThat(boards.get(boards.size() - 1).getRows()).extracting(RoomMessages.LeaderboardRow::getTankId)
                .doesNotContainAnyElementsOf(dominatorIds);
        assertThat(kit.results).isEmpty();

        connections.put(6L, kit.join(6L, room));
        RoomMessages.ModeState running = one.model.modeState;
        assertThat(running.getPhase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(running.getSecondsLeft()).isEqualTo(RULES.getMatch().getTimeLimitSeconds());
        assertThat(kit.results).as("the free-play lives end; the life of the join in this tick just starts again").hasSize(5)
                .allMatch(r -> r.getEndReason().equals(EndReason.MATCH_START.name()) && r.getMatch() == null && r.problem(kit.clock.instant()) == null);
        for (long account = 1; account <= 6; account++) {
            Tank tank = kit.tankOf(room, account);
            assertThat(tank.alive).isTrue();
            assertThat(tank.level).isEqualTo(1);
            assertThat(tank.startTick).isEqualTo(room.world().tick);
            assertThat(tank.team).isEqualTo(account % 2 == 1 ? BLUE : RED);
            assertThat(RULES.getTeams().base(tank.team).contains(tank.x, tank.z)).isTrue();
        }
        assertThat(lifeEnds(one)).extracting(SelfMessages.LifeEnd::getReason).containsExactly(EndReason.MATCH_START.code());

        play(room, 1);
        assertThat(one.model.modeState.getSecondsLeft()).isEqualTo(RULES.getMatch().getTimeLimitSeconds() - 1);
    }

    @Test
    void aTeamThatHoldsEveryDominatorForAMinuteWinsThenTheNextMatchStarts() {
        Room room = sixPlayers();
        holdAll(room, BLUE);
        play(room, HOLD_ALL - 1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(connections.get(1L).model.modeState.getTeams())
                .containsExactly(new RoomMessages.TeamState(BLUE, 3, 4), new RoomMessages.TeamState(RED, 3, 0));
        Tank layer = kit.tankOf(room, 1);
        long tick = room.world().tick;
        room.world().mines.add(layer, layer.x + 3, layer.z, tick, tick + 90L * T);
        kit.ticks(1);
        assertThat(connections.get(1L).model.mines).hasSize(1);
        play(room, 2);
        assertThat(room.world().mines.size()).as("no mine waits for the next match").isZero();
        assertThat(connections.get(1L).model.mines).isEmpty();

        RoomMessages.ModeState state = connections.get(1L).model.modeState;
        assertThat(state.getPhase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        assertThat(state.getLastWinner()).isEqualTo(BLUE);
        assertThat(state.getSecondsLeft()).isBetween(RULES.getMatch().getIntermissionSeconds() - 1,
                RULES.getMatch().getIntermissionSeconds());
        UUID matchId = finalLife(1).getMatch().getMatchId();
        RoomStatus.MatchState status = room.status().getMatch();
        assertThat(status.getPhase()).isEqualTo("INTERMISSION");
        assertThat(status.getMatchId()).as("the last match, to look up in ranking").isEqualTo(matchId.toString());
        assertThat(status.getLastWinner()).isEqualTo(BLUE);
        for (long account = 1; account <= 6; account++) {
            LifeResult life = finalLife(account);
            MatchPart part = life.getMatch();
            boolean blue = account % 2 == 1;
            assertThat(life.problem(kit.clock.instant())).isNull();
            assertThat(life.getMaxLevel()).as("a real life").isGreaterThanOrEqualTo(1);
            assertThat(part.getMatchId()).isEqualTo(matchId);
            assertThat(part.getEndReason()).isEqualTo("GOAL");
            assertThat(part.getPlayers()).as("the final lives of the match").isEqualTo(6);
            assertThat(part.getWinner()).isEqualTo(BLUE);
            assertThat(part.getCounted()).isTrue();
            assertThat(part.getTeam()).isEqualTo(blue ? BLUE : RED);
            assertThat(part.getSeconds()).isGreaterThanOrEqualTo(HOLD_ALL);
            assertThat(part.getQualified()).as("active for the whole match").isTrue();
            assertThat(part.getWon()).isEqualTo(blue);
            assertThat(kit.tankOf(room, account).alive).isFalse();
        }
        assertThat(lifeEnds(connections.get(2L))).extracting(SelfMessages.LifeEnd::getReason).last()
                .isEqualTo(EndReason.MATCH_END.code());

        FakeConnection two = connections.get(2L);
        room.command(two, 2L, new ClientMessage.Respawn());
        kit.ticks(1);
        assertThat(kit.tankOf(room, 2).alive).as("no respawn in the intermission").isFalse();

        play(room, RULES.getMatch().getIntermissionSeconds());
        state = connections.get(1L).model.modeState;
        assertThat(state.getPhase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(state.getLastWinner()).isEqualTo(BLUE);
        assertThat(state.getDominators()).extracting(RoomMessages.DominatorState::getTeam).containsOnly(Codes.TEAM_NONE);
        for (long account = 1; account <= 6; account++) {
            assertThat(kit.tankOf(room, account).alive).isTrue();
            assertThat(kit.tankOf(room, account).level).isEqualTo(1);
        }

        room.stop(EndReason.DRAIN, Codes.Kick.SERVER_STOP);
        kit.ticks(1);
        for (long account = 1; account <= 6; account++) {
            List<LifeResult> finals = finalLives(account);
            assertThat(finals).hasSize(2);
            MatchPart part = finals.get(1).getMatch();
            assertThat(part.getMatchId()).isNotEqualTo(matchId);
            assertThat(part.getEndReason()).isEqualTo("DRAIN");
            assertThat(part.getWinner()).isZero();
            assertThat(part.getCounted()).isFalse();
            assertThat(part.getQualified()).isFalse();
            assertThat(part.getWon()).isNull();
            assertThat(connections.get(account).closeStatus).isEqualTo(Codes.Kick.SERVER_STOP.closeStatus());
        }
        assertThat(room.isClosed()).isTrue();
    }

    @Test
    void theDeadAndWhoLeftGetAnEmptyFinalLifeAndAllLivesOfTheMatchCount() {
        Room room = sixPlayers();
        kit.reserve(room.id(), 7L);
        connections.put(7L, kit.join(7L, room));
        assertThat(kit.tankOf(room, 7).team).isEqualTo(BLUE);
        play(room, 2);

        Tank one = kit.tankOf(room, 1);
        Tank two = kit.tankOf(room, 2);
        two.kills = 1;
        two.exp += 500;
        kit.ticks(1); // its level ups first, so the health of 1 stays
        killWithBullets(room, one, two);
        room.command(connections.get(7L), 7L, new ClientMessage.Leave());
        holdAll(room, RED);
        play(room, HOLD_ALL - 3);
        kit.tankOf(room, 4).lastTankDamageTick = room.world().tick; // in a fight: its tank stays for 10 s after the Leave
        room.command(connections.get(4L), 4L, new ClientMessage.Leave());
        play(room, 4);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        assertThat(kit.resultsOf(4)).as("left during the fight, 3 s before the win").extracting(LifeResult::getEndReason)
                .containsExactly(EndReason.MATCH_START.name(), EndReason.LEFT.name(), EndReason.MATCH_END.name());
        assertThat(kit.resultsOf(4).get(1).getMatch()).isNull();
        MatchPart gone = finalLife(4).getMatch();
        assertThat(gone.getWon()).as("its team won").isTrue();
        assertThat(gone.getQualified()).as("but it wasn't there at the end").isFalse();
        assertThat(finalLife(4).getMaxLevel()).as("an empty life").isZero();
        assertThat(kit.tankOf(room, 4)).as("out of the room").isNull();
        List<SelfMessages.LifeEnd> ends = lifeEnds(connections.get(1L));
        assertThat(ends.get(ends.size() - 1).getReason()).isEqualTo(EndReason.MATCH_END.code());
        assertThat(ends.get(ends.size() - 1).getRespawnLevel()).as("the next life starts at level 1").isEqualTo(1);

        LifeResult empty = finalLife(2);
        assertThat(empty.problem(kit.clock.instant())).isNull();
        assertThat(empty.getStartedAt()).isEqualTo(empty.getEndedAt());
        assertThat(empty.getScore()).isZero();
        assertThat(empty.getEarned()).isZero();
        assertThat(empty.getKills()).isZero();
        assertThat(empty.getActiveSeconds()).isZero();
        assertThat(empty.getTeam()).isEqualTo(RED);
        assertThat(empty.getMatch().getKills()).as("the life it lost counts").isEqualTo(1);
        assertThat(empty.getMatch().getScore()).isEqualTo(finalOrKilled(2, EndReason.KILLED).getEarned()).isGreaterThanOrEqualTo(500);
        assertThat(empty.getMatch().getWon()).isTrue();
        assertThat(empty.getMatch().getQualified()).as("2 s active").isFalse();
        assertThat(lifeEnds(connections.get(2L))).as("nothing on the screen of the dead").extracting(SelfMessages.LifeEnd::getReason)
                .containsExactly(EndReason.MATCH_START.code(), EndReason.KILLED.code());

        assertThat(finalLife(1).getKills()).isEqualTo(1);
        assertThat(finalLife(1).getMatch().getKills()).isEqualTo(1);
        assertThat(finalLife(1).getMatch().getWon()).isFalse();
        assertThat(finalLife(1).getMatch().getPlayers()).as("1 to 6 and 7, who left").isEqualTo(7);
        assertThat(kit.resultsOf(7)).as("left before the end").extracting(LifeResult::getEndReason)
                .containsExactly(EndReason.LEFT.name(), EndReason.MATCH_END.name());
        assertThat(kit.resultsOf(7).get(0).getMatch()).isNull();
        assertThat(finalLife(7).getMatch().getWon()).as("a guild member who left the losing team still lost (guild.md §3)").isFalse();
        assertThat(finalLife(7).getMatch().getQualified()).isFalse();
        assertThat(finalLife(7).getTeam()).isEqualTo(BLUE);
        assertThat(finalLife(7).problem(kit.clock.instant())).isNull();
    }

    @Test
    void aTeamWithoutConnectedHumansForThirtySecondsGivesUpAndTheRoomWaitsAgain() {
        Room room = sixPlayers();
        play(room, 5);
        for (long account = 2; account <= 6; account += 2) {
            room.command(connections.get(account), account, new ClientMessage.Leave());
        }
        kit.ticks(1);
        assertThat(room.playerCount()).isEqualTo(3);
        play(room, RULES.getMatch().getForfeitSeconds() - 1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        play(room, 1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        assertThat(connections.get(1L).model.modeState.getLastWinner()).isEqualTo(BLUE);
        for (long account = 1; account <= 5; account += 2) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo("FORFEIT");
            assertThat(part.getWinner()).isEqualTo(BLUE);
            assertThat(part.getCounted()).as("Red had 3 humans for 5 of 35 s").isFalse();
            assertThat(part.getQualified()).isFalse();
            assertThat(part.getWon()).isTrue();
        }
        for (long account = 2; account <= 6; account += 2) {
            assertThat(finalLife(account).getMatch().getWon()).as("left the team that gave up: lost").isFalse();
            assertThat(finalLife(account).getMatch().getPlayers()).isEqualTo(6);
        }

        play(room, RULES.getMatch().getIntermissionSeconds());
        RoomMessages.ModeState state = connections.get(1L).model.modeState;
        assertThat(state.getPhase()).isEqualTo(RoomMessages.ModeState.WAITING);
        assertThat(state.getTeams()).containsExactly(new RoomMessages.TeamState(BLUE, 3, 0), new RoomMessages.TeamState(RED, 0, 0));
        Tank one = kit.tankOf(room, 1);
        assertThat(one.alive).as("free play").isTrue();
        Tank a = dominators(room).get(0);
        a.team = RED;
        place(one, a.x + 20, a.z);
        one.protectedNow = false;
        one.health = 1;
        int before = kit.results.size();
        for (int i = 0; i < 3 * T && one.alive; i++) {
            kit.ticks(1);
        }
        assertThat(one.alive).as("a held dominator shoots in free play too").isFalse();
        LifeResult killed = kit.results.get(kit.results.size() - 1);
        assertThat(kit.results).hasSize(before + 1);
        assertThat(killed.getEndReason()).isEqualTo(EndReason.KILLED.name());
        assertThat(killed.getKillerAccountId()).as("a dominator is nobody's kill").isNull();
        assertThat(killed.getMatch()).isNull();
        assertThat(a.exp).as("and gets no exp").isEqualTo(SimKit.DATA.getBattle().getLevels().totalExp(RULES.getDomination().getLevel()));
        room.command(connections.get(1L), 1L, new ClientMessage.Respawn());
        kit.ticks(1);
        assertThat(kit.tankOf(room, 1).alive).as("respawn in free play").isTrue();
    }

    @Test
    void aJoinInTheIntermissionWaitsInAStillWorldAndStartsWithTheMatch() {
        Room room = sixPlayers();
        holdAll(room, BLUE);
        play(room, HOLD_ALL + 1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);

        kit.reserve(room.id(), 7L);
        FakeConnection seven = kit.join(7L, room);
        long joinTick = room.world().tick;
        connections.put(7L, seven);
        assertThat(seven.model.modeState.getPhase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        Tank tank = kit.tankOf(room, 7);
        assertThat(tank.alive).isTrue();
        double x = tank.x;
        double z = tank.z;
        long exp = (long) tank.exp;
        for (int i = 0; i < 2 * T; i++) {
            kit.input(room, seven, 7L, 127, 127, i * 300, true);
            kit.ticks(1);
        }
        room.command(seven, 7L, new ClientMessage.AddStat(1, 1));
        kit.ticks(1);
        assertThat(tank.x).as("the world stands still").isEqualTo(x);
        assertThat(tank.z).isEqualTo(z);
        assertThat(tank.unspent).as("no skill points spent").isEqualTo(SimKit.DATA.getBattle().getLevels().skillPointsAt(1));
        assertThat((long) tank.exp).isEqualTo(exp);

        play(room, RULES.getMatch().getIntermissionSeconds());
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(tank.alive).isTrue();
        assertThat(tank.startTick).as("a new life with the match").isGreaterThan(joinTick);
        assertThat(kit.resultsOf(7)).as("nothing happened in the life of the intermission").isEmpty();
        assertThat(lifeEnds(seven)).isEmpty();
    }

    @Test
    void whileTheNodeDrainsTheMatchPlaysToItsEndThenTheRoomStops() {
        Room room = sixPlayers();
        kit.manager.drain(15);
        holdAll(room, RED);
        play(room, HOLD_ALL + 1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        assertThat(finalLife(1).getMatch().getCounted()).as("the match itself ended").isTrue();

        play(room, RULES.getMatch().getIntermissionSeconds());
        assertThat(room.isClosed()).isTrue();
        for (long account = 1; account <= 6; account++) {
            assertThat(connections.get(account).closeStatus).isEqualTo(Codes.Kick.SERVER_STOP.closeStatus());
            assertThat(finalLives(account)).as("no second match").hasSize(1);
        }
    }

    @Test
    void atTheTimeLimitTheTeamThatHoldsMoreDominatorsWins() {
        Room room = sixPlayers();
        List<Tank> dominators = dominators(room);
        dominators.get(0).team = RED;
        dominators.get(1).team = RED;
        dominators.get(2).team = BLUE;
        play(room, RULES.getMatch().getTimeLimitSeconds() - 1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(connections.get(1L).model.modeState.getSecondsLeft()).isEqualTo(1);
        play(room, 1);
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        for (long account = 1; account <= 6; account++) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo("TIME");
            assertThat(part.getWinner()).isEqualTo(RED);
            assertThat(part.getQualified()).isTrue();
            assertThat(part.getSeconds()).isBetween(RULES.getMatch().getTimeLimitSeconds() - 1, RULES.getMatch().getTimeLimitSeconds());
            assertThat(part.getWon()).isEqualTo(account % 2 == 0);
        }
    }

    // ----------------------------------------------------------------

    /** Accounts 1 to 6 one by one: 1, 3, 5 Blue, 2, 4, 6 Red; the 6th join starts the match. */
    private Room sixPlayers() {
        Room room = kit.newRoom(1L);
        for (long account = 2; account <= 6; account++) {
            kit.reserve(room.id(), account);
        }
        for (long account = 1; account <= 6; account++) {
            connections.put(account, kit.join(account, room));
        }
        assertThat(phase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        return room;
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

    /** Away from the dominators: the shooter below the victim (health 1), firing up until it dies. */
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

    private LifeResult finalOrKilled(long account, EndReason reason) {
        return kit.resultsOf(account).stream().filter(r -> r.getEndReason().equals(reason.name())).findFirst()
                .orElseThrow(AssertionError::new);
    }

    private int phase() {
        return connections.get(1L).model.modeState.getPhase();
    }

    private static void holdAll(Room room, int team) {
        for (Tank d : dominators(room)) {
            d.team = team;
        }
    }

    private static List<Tank> dominators(Room room) {
        List<Tank> list = new ArrayList<>();
        for (int i = 0; i < room.world().tankIds.size(); i++) {
            Tank tank = room.world().tanks[room.world().tankIds.get(i)];
            if (tank.dominator) {
                list.add(tank);
            }
        }
        return list;
    }

    private List<LifeResult> finalLives(long account) {
        return kit.resultsOf(account).stream().filter(r -> r.getEndReason().equals(EndReason.MATCH_END.name()))
                .collect(Collectors.toList());
    }

    private LifeResult finalLife(long account) {
        List<LifeResult> finals = finalLives(account);
        assertThat(finals).as("the final lives of %s", account).hasSize(1);
        return finals.get(0);
    }

    private static List<SelfMessages.LifeEnd> lifeEnds(FakeConnection connection) {
        return connection.all(SelfMessages.LifeEnd.class);
    }

    private static List<Integer> rosterFlags(FakeConnection connection, List<Integer> tankIds) {
        List<Integer> flags = new ArrayList<>();
        for (RoomMessages.RosterAdd add : connection.all(RoomMessages.RosterAdd.class)) {
            for (RoomMessages.RosterEntry e : add.getTanks()) {
                if (tankIds.contains(e.getTankId())) {
                    flags.add(e.getFlags());
                }
            }
        }
        assertThat(flags).isNotEmpty();
        return flags;
    }
}
