package io.tanio.gameserver.room;

import static java.util.Arrays.asList;
import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.data.RuleSet;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.SelfMessages;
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
 * Guild War rooms (guild-battles.md §2, D165, D174, D183): closed to all but the lineup, a warm-up without damage, the KILLS goal at
 * level 15, a respawn after 5 s, overtime after a tie, a forfeit or VOID for sides that don't come, one match and an end screen, then
 * the room closes; the DOMINATION rule set with three dominators and no overtime.
 */
class GuildWarRoomTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final ModeRules RULES = SimKit.DATA.mode(Mode.GUILD_WAR);
    private static final int WARM_UP = RULES.getGuildMatch().getWarmUpSeconds();
    private static final int RESPAWN_DELAY = RULES.getGuildMatch().getRespawnDelaySeconds();
    private static final int START_LEVEL = RULES.getGuildMatch().getStartLevel();
    private static final int END_SCREEN = RULES.getMatch().getIntermissionSeconds();
    private static final int HOLD_ALL = RULES.getDomination().getHoldAllSeconds();

    private final RoomKit kit = new RoomKit();
    private final Map<Long, FakeConnection> connections = new LinkedHashMap<>();
    private final Map<Long, Room> roomOf = new LinkedHashMap<>();

    GuildWarRoomTest() {
        kit.mode = Mode.GUILD_WAR;
    }

    @Test
    void onlyTheLineupComesInTheWarmUpHurtsNobodyThenTheMatchRunsWithTheLivesOfTheWarmUp() {
        Room room = kit.newGuildMatch(lineup(77, false, asList(1L, 2L, 3L, 4L, 5L), asList(6L, 7L, 8L, 9L, 10L)));
        join(room, 1, 10);
        FakeConnection one = connections.get(1L);
        RoomMessages.ModeState first = one.all(RoomMessages.ModeState.class).get(0);
        assertThat(first.getPhase()).isEqualTo(RoomMessages.ModeState.WARMUP);
        assertThat(first.getSecondsLeft()).isEqualTo(WARM_UP);
        assertThat(first.getGoal()).as("5 v 5: the first side to 30 kills").isEqualTo(30);
        assertThat(first.getDominators()).as("KILLS: the dominators of the file stay out").isEmpty();
        for (long account = 1; account <= 10; account++) {
            Tank tank = kit.tankOf(room, account);
            assertThat(tank.team).isEqualTo(account <= 5 ? BLUE : RED);
            assertThat(tank.level).isEqualTo(START_LEVEL);
            assertThat(tank.unspent).as("the skill points of level 15").isEqualTo(SimKit.DATA.getBattle().getLevels().skillPointsAt(15));
            assertThat(RULES.getTeams().base(tank.team).contains(tank.x, tank.z)).isTrue();
        }

        FakeConnection stranger = new FakeConnection("account 11");
        kit.hello(stranger, kit.ticket(11, room).build());
        kit.ticks(1);
        assertThat(stranger.closeStatus).as("not on the lineup").isEqualTo(Codes.Refuse.ROOM_CLOSED.closeStatus());
        assertThat(kit.reserve(room.id(), 11L).getProblem()).isEqualTo(Reservation.Problem.NOT_LISTED);
        assertThat(kit.reserve(room.id(), 7L).getTeam()).as("a new ticket for a starter: its side").isEqualTo(RED);

        Tank shooter = kit.tankOf(room, 1);
        Tank victim = kit.tankOf(room, 6);
        Tank intruder = kit.tankOf(room, 7);
        place(shooter, 0, 0);
        place(victim, 0, 12);
        victim.protectedNow = false;
        place(intruder, -175, -175); // in the base of Blue
        intruder.protectedNow = false;
        shooter.itemsLeft[Codes.ITEM_SCOPE] = 1;
        double health = victim.health;
        boolean fired = false;
        for (int i = 0; i < 2 * Protocol.TICK_RATE; i++) {
            kit.input(room, one, 1, 0, 0, 0, true);
            kit.ticks(1);
            fired |= room.world().bullets.size() > 0;
        }
        assertThat(fired).as("the shots fly").isTrue();
        assertThat(victim.health).as("no damage in the warm-up").isEqualTo(health);
        assertThat(intruder.health).as("no enemy base either").isEqualTo(intruder.maxHealth);
        assertThat(room.simulation().items().use(shooter, Codes.ITEM_SCOPE)).as("no equipment").isFalse();
        place(intruder, 0, 100);

        play(WARM_UP);
        RoomMessages.ModeState running = one.model.modeState;
        assertThat(running.getPhase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(running.getSecondsLeft()).isBetween(RULES.getMatch().getTimeLimitSeconds() - 3, RULES.getMatch().getTimeLimitSeconds());
        assertThat(kit.results).as("the lives of the warm-up go on").isEmpty();
        assertThat(room.simulation().items().use(shooter, Codes.ITEM_SCOPE)).isTrue();

        killWithBullets(room, shooter, victim);
        kit.ticks(1);
        assertThat(one.model.modeState.getTeams()).containsExactly(new RoomMessages.TeamState(BLUE, 5, 1),
                new RoomMessages.TeamState(RED, 5, 0));
        SelfMessages.LifeEnd end = last(connections.get(6L).all(SelfMessages.LifeEnd.class));
        assertThat(end.getRespawnLevel()).as("half of 15 is less than the start level").isEqualTo(START_LEVEL);
        assertThat(end.getRespawnSeconds()).isEqualTo(RESPAWN_DELAY);
        assertThat(kit.resultsOf(6)).extracting(LifeResult::getEndReason).containsExactly(EndReason.KILLED.name());

        room.command(connections.get(6L), 6, new ClientMessage.Respawn());
        kit.ticks(1);
        assertThat(victim.alive).as("too early: it waits").isFalse();
        play(RESPAWN_DELAY);
        assertThat(victim.alive).isTrue();
        assertThat(victim.level).isEqualTo(START_LEVEL);
        assertThat(RULES.getTeams().base(RED).contains(victim.x, victim.z)).isTrue();
    }

    @Test
    void theFirstSideToTheGoalWinsThenComeTheEndScreenAndTheEndOfTheRoom() {
        Room room = kit.newGuildMatch(lineup(78, false, asList(1L), asList(2L)));
        join(room, 1, 2);
        play(WARM_UP);
        play(61); // both play long enough to qualify
        Tank blue = kit.tankOf(room, 1);
        for (int kill = 1; kill <= 6; kill++) {
            Tank red = kit.tankOf(room, 2);
            if (!red.alive) {
                room.command(connections.get(2L), 2, new ClientMessage.Respawn());
                play(RESPAWN_DELAY + 1);
            }
            killWithBullets(room, blue, red);
        }
        kit.ticks(1);

        RoomMessages.ModeState end = connections.get(1L).model.modeState;
        assertThat(end.getPhase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        assertThat(end.getLastWinner()).isEqualTo(BLUE);
        assertThat(end.getGoal()).as("1 v 1").isEqualTo(6);
        assertThat(end.getTeams()).extracting(RoomMessages.TeamState::getScore).containsExactly(6, 0);
        MatchPart won = finalLife(1).getMatch();
        MatchPart lost = finalLife(2).getMatch();
        assertThat(won.getEndReason()).isEqualTo(MatchEnd.GOAL.name());
        assertThat(won.getGuildMatchId()).isEqualTo(78L);
        assertThat(won.getMatchId()).isEqualTo(lost.getMatchId());
        assertThat(won.getCounted() && won.getQualified() && won.getWon()).isTrue();
        assertThat(won.getKills()).isEqualTo(6);
        assertThat(won.getPlayers()).isEqualTo(2);
        assertThat(lost.getQualified()).isTrue();
        assertThat(lost.getWon()).isFalse();
        assertThat(finalLife(2).problem(kit.clock.instant())).isNull();

        play(END_SCREEN);
        for (FakeConnection c : connections.values()) {
            assertThat(c.closeStatus).as("back to the lobby").isEqualTo(Codes.Kick.ROOM_CLOSED.closeStatus());
        }
        assertThat(room.isClosed()).isTrue();
        assertThat(kit.manager.room(room.id())).isNull();
        assertThat(finalLives(1)).as("one match").hasSize(1);
    }

    @Test
    void theDominationRuleSetHasThreeDominatorsHoldingAllOfThemAMinuteWinsAndATieAtTheTimeLimitIsADrawWithoutOvertime() {
        Room held = kit.newGuildMatch(lineup(84, false, RuleSet.DOMINATION, asList(1L), asList(2L)));
        join(held, 1, 2);
        Room even = kit.newGuildMatch(lineup(85, false, RuleSet.DOMINATION, asList(3L), asList(4L)));
        join(even, 3, 4);
        assertThat(dominators(held)).as("west, centre, east of guild-war.json").hasSize(3);
        assertThat(held.status().getBots()).as("a dominator is a part of the map, not a seat").isZero();
        play(WARM_UP);
        RoomMessages.ModeState running = connections.get(1L).model.modeState;
        assertThat(running.getPhase()).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(running.getGoal()).as("no kill goal").isZero();
        assertThat(running.getDominators()).hasSize(3).allMatch(d -> d.getTeam() == Codes.TEAM_NONE);

        for (Tank d : dominators(held)) {
            d.team = RED;
        }
        play(HOLD_ALL - 1);
        assertThat(phase(1)).isEqualTo(RoomMessages.ModeState.RUNNING);
        assertThat(connections.get(1L).model.modeState.getTeams()).extracting(RoomMessages.TeamState::getScore).containsExactly(0, 3);
        play(2);
        MatchPart part = finalLife(2).getMatch();
        assertThat(part.getEndReason()).isEqualTo(MatchEnd.GOAL.name());
        assertThat(part.getWinner()).isEqualTo(RED);
        assertThat(part.getGuildMatchId()).isEqualTo(84L);
        assertThat(phase(1)).isEqualTo(RoomMessages.ModeState.INTERMISSION);

        for (int s = 0; s < 700 && phase(3) == RoomMessages.ModeState.RUNNING; s++) {
            play(1);
        }
        MatchPart draw = finalLife(3).getMatch();
        assertThat(draw.getEndReason()).isEqualTo(MatchEnd.TIME.name());
        assertThat(draw.getWinner()).as("nobody held one: a draw at the time limit, no overtime").isZero();
        assertThat(kit.resultsOf(3)).filteredOn(r -> r.getMatch() != null).hasSize(1);
    }

    @Test
    void aSideShortAtTheEndOfTheWarmUpLosesByForfeitTwoShortSidesAreVoidAndAFriendlyMatchCountsForNobody() {
        Room forfeit = kit.newGuildMatch(lineup(79, false, asList(1L, 2L, 3L, 4L, 5L), asList(6L, 7L, 8L, 9L, 10L)));
        join(forfeit, 1, 3); // 3 of 5: enough
        join(forfeit, 6, 7); // 2 of 5: too few
        Room empty = kit.newGuildMatch(lineup(80, false, asList(11L, 12L, 13L, 14L, 15L), asList(16L, 17L, 18L, 19L, 20L)));
        join(empty, 11, 12);
        join(empty, 16, 17);
        Room friendly = kit.newGuildMatch(lineup(81, true, asList(21L), asList(22L)));
        join(friendly, 21, 21);
        play(WARM_UP);

        for (long account : asList(1L, 2L, 3L, 6L, 7L)) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo(MatchEnd.FORFEIT.name());
            assertThat(part.getWinner()).isEqualTo(BLUE);
            assertThat(part.getCounted()).as("it counts: the lobby takes rating from the side that didn't come").isTrue();
            assertThat(part.getQualified()).as("but nobody played").isFalse();
            assertThat(part.getPlayers()).isEqualTo(5);
            assertThat(part.getGuildMatchId()).isEqualTo(79L);
        }
        assertThat(connections.get(1L).model.modeState.getPhase()).isEqualTo(RoomMessages.ModeState.INTERMISSION);
        assertThat(last(connections.get(1L).all(SelfMessages.LifeEnd.class)).getRespawnSeconds()).as("the match ended it").isZero();
        for (long account : asList(11L, 12L, 16L, 17L)) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).isEqualTo(MatchEnd.VOID.name());
            assertThat(part.getWinner()).isZero();
            assertThat(part.getCounted()).isFalse();
        }
        MatchPart challenge = finalLife(21).getMatch();
        assertThat(challenge.getEndReason()).isEqualTo(MatchEnd.FORFEIT.name());
        assertThat(challenge.getWon()).isTrue();
        assertThat(challenge.getCounted()).as("friendly: nobody wins anything").isFalse();
        assertThat(finalLife(21).getFriendly()).as("and no quest or board counts it").isTrue();
        assertThat(finalLife(1).getFriendly()).isNull();
        assertThat(kit.results).allMatch(r -> r.problem(kit.clock.instant()) == null);
    }

    @Test
    void aTieAtTheTimeLimitGoesIntoOvertimeWhereTheNextKillWinsOrElseItIsADraw() {
        Room decided = kit.newGuildMatch(lineup(82, false, asList(1L), asList(2L)));
        join(decided, 1, 2);
        Room draw = kit.newGuildMatch(lineup(83, false, asList(3L), asList(4L)));
        join(draw, 3, 4);
        play(WARM_UP);
        Tank blue = kit.tankOf(decided, 1);
        Tank red = kit.tankOf(decided, 2);
        killWithBullets(decided, blue, red);
        room(2).command(connections.get(2L), 2, new ClientMessage.Respawn());
        play(RESPAWN_DELAY + 1);
        killWithBullets(decided, red, blue);
        decided.command(connections.get(1L), 1, new ClientMessage.Respawn());
        for (int s = 0; s < 700 && phase(1) == RoomMessages.ModeState.RUNNING; s++) {
            play(1);
        }

        RoomMessages.ModeState overtime = connections.get(1L).model.modeState;
        assertThat(overtime.getPhase()).isEqualTo(RoomMessages.ModeState.OVERTIME);
        assertThat(overtime.getSecondsLeft()).isBetween(RULES.getMatch().getOvertimeSeconds() - 1, RULES.getMatch().getOvertimeSeconds());
        assertThat(overtime.getTeams()).extracting(RoomMessages.TeamState::getScore).containsExactly(1, 1);
        assertThat(phase(3)).isEqualTo(RoomMessages.ModeState.OVERTIME);
        assertThat(kit.resultsOf(1)).noneMatch(r -> r.getMatch() != null);

        killWithBullets(decided, blue, red);
        kit.ticks(1);
        MatchPart part = finalLife(1).getMatch();
        assertThat(part.getEndReason()).isEqualTo(MatchEnd.TIME.name());
        assertThat(part.getWinner()).isEqualTo(BLUE);
        assertThat(phase(1)).isEqualTo(RoomMessages.ModeState.INTERMISSION);

        for (int s = 0; s < 200 && phase(3) == RoomMessages.ModeState.OVERTIME; s++) {
            play(1);
        }
        MatchPart even = finalLife(3).getMatch();
        assertThat(even.getEndReason()).isEqualTo(MatchEnd.TIME.name());
        assertThat(even.getWinner()).as("a draw after the overtime").isZero();
        assertThat(even.getWon()).isNull();
        assertThat(even.getCounted()).isTrue();
    }

    @Test
    void whoLeavesComesBackOnItsSideWhenEverybodyIsGoneTheMatchIsVoidAndAStopEndsTheWarmUp() {
        Room room = kit.newGuildMatch(lineup(84, false, asList(1L, 2L), asList(3L, 4L)));
        join(room, 1, 4);
        play(WARM_UP);
        play(2);
        room.command(connections.get(2L), 2, new ClientMessage.Leave());
        kit.ticks(1);
        assertThat(kit.tankOf(room, 2)).isNull();
        assertThat(kit.reserve(room.id(), 2L).getTeam()).isEqualTo(BLUE);
        connections.put(2L, kit.join(2, room));
        assertThat(kit.tankOf(room, 2).team).isEqualTo(BLUE);
        assertThat(kit.tankOf(room, 2).level).isEqualTo(START_LEVEL);
        play(2);

        for (long account = 1; account <= 4; account++) {
            room.command(connections.get(account), account, new ClientMessage.Leave());
        }
        kit.seconds(RULES.getMatch().getForfeitSeconds() + 1); // nobody is connected
        for (long account = 1; account <= 4; account++) {
            MatchPart part = finalLife(account).getMatch();
            assertThat(part.getEndReason()).as("every side gave up").isEqualTo(MatchEnd.VOID.name());
            assertThat(part.getCounted() || part.getQualified()).isFalse();
        }
        play(END_SCREEN);
        assertThat(room.isClosed()).isTrue();

        Room stopped = kit.newGuildMatch(lineup(85, false, asList(5L), asList(6L)));
        join(stopped, 5, 6);
        stopped.stop(EndReason.DRAIN, Codes.Kick.SERVER_STOP);
        kit.ticks(1);
        MatchPart drained = finalLife(5).getMatch();
        assertThat(drained.getEndReason()).isEqualTo(MatchEnd.DRAIN.name());
        assertThat(drained.getGuildMatchId()).as("the lobby learns at once that it is void").isEqualTo(85L);
        assertThat(stopped.isClosed()).isTrue();
    }

    @Test
    void anEmptyGuildRoomWaitsForItsStartersAndEndsItsMatchItselfAlsoWhileTheNodeDrains() {
        Room late = kit.newGuildMatch(lineup(86, false, asList(1L, 2L), asList(3L, 4L)));
        Room nobody = kit.newGuildMatch(lineup(87, false, asList(5L), asList(6L)));
        kit.manager.drain(15);
        play(3);
        assertThat(late.isClosed()).as("it holds no seats, but its starters may still come").isFalse();
        join(late, 1, 4);
        play(WARM_UP);
        assertThat(phase(1)).isEqualTo(RoomMessages.ModeState.RUNNING);

        for (long account = 1; account <= 4; account++) {
            late.command(connections.get(account), account, new ClientMessage.Leave());
        }
        kit.seconds(RULES.getMatch().getForfeitSeconds() + 1);
        for (long account = 1; account <= 4; account++) {
            assertThat(finalLife(account).getMatch().getEndReason()).as("void, not just closed").isEqualTo(MatchEnd.VOID.name());
        }
        kit.seconds(2);
        assertThat(late.isClosed()).as("empty after its match, while the node drains").isTrue();
        assertThat(nobody.isClosed()).isTrue();
        assertThat(kit.resultsOf(5)).as("nobody came: no result, the lobby's timeout ends it").isEmpty();
    }

    // ----------------------------------------------------------------

    private static Lineup lineup(long guildMatchId, boolean friendly, List<Long> blue, List<Long> red) {
        return lineup(guildMatchId, friendly, RuleSet.KILLS, blue, red);
    }

    private static Lineup lineup(long guildMatchId, boolean friendly, RuleSet ruleSet, List<Long> blue, List<Long> red) {
        return new Lineup(guildMatchId, friendly, ruleSet, asList(new Lineup.Side(BLUE, 501, blue), new Lineup.Side(RED, 502, red)));
    }

    private void join(Room room, long from, long to) {
        for (long account = from; account <= to; account++) {
            connections.put(account, kit.join(account, room));
            roomOf.put(account, room);
        }
    }

    private Room room(long account) {
        return roomOf.get(account);
    }

    /**
     * Every connected player turns its gun once a second, for that many seconds: so it isn't idle, and its last tick is new (a
     * client sends Input in every tick; one that is 10 s behind is kicked as too slow).
     */
    private void play(int seconds) {
        for (int s = 0; s < seconds; s++) {
            for (Map.Entry<Long, FakeConnection> e : connections.entrySet()) {
                Room room = room(e.getKey());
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

    private static void place(Tank tank, double x, double z) {
        tank.x = x;
        tank.z = z;
        tank.prevX = x;
        tank.prevZ = z;
        tank.vx = 0;
        tank.vz = 0;
    }

    private int phase(long account) {
        return connections.get(account).model.modeState.getPhase();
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

    private static <T> T last(List<T> list) {
        assertThat(list).isNotEmpty();
        return list.get(list.size() - 1);
    }
}
