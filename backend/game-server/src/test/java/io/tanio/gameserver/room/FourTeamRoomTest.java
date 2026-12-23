package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.Values;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A room of 4 Teams (game-modes.md §7, D162): the code of 2 Teams (TeamRoomTest) with four teams of 6 seats, 5 below the soft cap.
 */
class FourTeamRoomTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final int GREEN = Codes.TEAM_GREEN;
    private static final int PURPLE = Codes.TEAM_PURPLE;
    private static final ModeRules.Teams TEAMS = SimKit.DATA.mode(Mode.TEAMS4).getTeams();

    private final RoomKit kit = new RoomKit();

    FourTeamRoomTest() {
        kit.mode = Mode.TEAMS4;
    }

    @Test
    void newPlayersGoToTheSmallestTeamThenTheLowerNumberAndAPartyStaysTogether() {
        Reservation first = kit.reserve(null, 1L);
        assertThat(first.getTeam()).isEqualTo(BLUE);
        String room = first.getRoomId();

        assertThat(kit.reserve(room, 2L).getTeam()).isEqualTo(RED);
        assertThat(kit.reserve(room, 3L).getTeam()).isEqualTo(GREEN);
        assertThat(kit.reserve(room, 4L).getTeam()).isEqualTo(PURPLE);
        assertThat(kit.reserve(room, 5L, 6L).getTeam()).as("all have 1: the lower number").isEqualTo(BLUE);
        assertThat(kit.reserve(room, 7L, 8L, 9L).getTeam()).as("3, 1, 1, 1").isEqualTo(RED);
        assertThat(kit.reserve(room, 10L).getTeam()).as("3, 4, 1, 1").isEqualTo(GREEN);
        assertThat(kit.reserve(room, 11L, 12L, 13L, 14L).getTeam()).as("3, 4, 2, 1: Purple has room for 4").isEqualTo(PURPLE);
        assertThat(kit.reserve(room, 15L, 16L, 17L).getTeam()).as("3, 4, 2, 5: Green, the smallest").isEqualTo(GREEN);
    }

    @Test
    void theSoftCapIsFivePerTeamAndTheSixthSeatIsForJoiningAFriend() {
        Room room = kit.newRoom(1L, 2L, 3L, 4L, 5L);
        kit.join(1, room);
        assertThat(kit.reserve(room.id(), 11L, 12L, 13L, 14L, 15L).getTeam()).isEqualTo(RED);
        assertThat(kit.reserve(room.id(), 21L, 22L, 23L, 24L, 25L).getTeam()).isEqualTo(GREEN);
        assertThat(kit.reserve(room.id(), 31L, 32L, 33L, 34L).getTeam()).isEqualTo(PURPLE);
        assertThat(kit.reserve(room.id(), 41L, 42L).getProblem()).as("no team has 2 seats below 5")
                .isEqualTo(Reservation.Problem.ROOM_FULL);
        assertThat(kit.reserve(room.id(), 41L).getTeam()).isEqualTo(PURPLE);
        assertThat(kit.reserve(room.id(), 42L).getProblem()).as("20 of 24: the soft cap").isEqualTo(Reservation.Problem.ROOM_FULL);

        assertThat(kit.reserveWith(room.id(), 1L, 50L).getTeam()).as("the 6th seat of Blue").isEqualTo(BLUE);
        assertThat(kit.reserveWith(room.id(), 1L, 51L).getProblem()).isEqualTo(Reservation.Problem.ROOM_FULL);
    }

    @Test
    void theBattleLevelsOfTheHumansBreakATie() {
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        kit.reserve(room.id(), 3L);
        kit.reserve(room.id(), 4L);
        for (long account = 1; account <= 4; account++) {
            kit.join(account, room);
        }
        kit.tankOf(room, 1).level = 30;
        kit.tankOf(room, 2).level = 20;
        kit.tankOf(room, 4).level = 20;

        assertThat(kit.reserve(room.id(), 5L).getTeam()).as("Green has the lowest levels").isEqualTo(GREEN);
    }

    @Test
    void theClientsSeeFourTeamsAndFourBases() {
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        kit.reserve(room.id(), 3L);
        kit.reserve(room.id(), 4L);
        FakeConnection green = null;
        for (long account = 1; account <= 4; account++) {
            FakeConnection c = kit.join(account, room);
            if (account == 3) {
                green = c;
            }
        }
        kit.ticks(2);
        for (long account = 1; account <= 4; account++) {
            Tank tank = kit.tankOf(room, account);
            assertThat(tank.team).isEqualTo((int) account);
            assertThat(TEAMS.base(tank.team).contains(tank.x, tank.z)).as("a life starts in the own base").isTrue();
        }

        assertThat(green.model.welcome.getMode()).isEqualTo(Mode.TEAMS4.id());
        assertThat(green.model.welcome.getMapHalfSize()).isEqualTo(240);
        assertThat(green.model.welcome.getTeam()).isEqualTo(GREEN);
        List<RoomMessages.Welcome.Base> bases = green.model.welcome.getBases();
        assertThat(bases).extracting(RoomMessages.Welcome.Base::getTeam).containsExactly(BLUE, RED, GREEN, PURPLE);
        assertThat(bases.get(2).getMinX()).isEqualTo(Values.pos(-240));
        assertThat(bases.get(2).getMaxZ()).isEqualTo(Values.pos(240));
        assertThat(green.model.teams.get(kit.tankOf(room, 4).id)).isEqualTo(PURPLE);
    }

    @Test
    void theStatusCountsFourTeamsAndALifeResultNamesItsTeam() {
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        kit.reserve(room.id(), 3L);
        kit.reserve(room.id(), 4L);
        kit.join(4, room);
        kit.seconds(1);

        assertThat(room.status().getTeams()).containsExactly(new RoomStatus.TeamCount(BLUE, 0, 0, 1),
                new RoomStatus.TeamCount(RED, 0, 0, 1), new RoomStatus.TeamCount(GREEN, 0, 0, 1),
                new RoomStatus.TeamCount(PURPLE, 1, 0, 0));

        kit.manager.kick(4, Codes.Kick.ADMIN);
        kit.ticks(2);
        assertThat(kit.resultsOf(4)).extracting(LifeResult::getTeam).containsExactly(PURPLE);
    }

    /**
     * fill-to 8: each team gets max(the largest team's humans and held seats, 2) tanks, up to 6, and no bot dies in an enemy base.
     * The highest numbers need bots of three teams alive at once; with the fixed seed of RoomKit they are, and the check in every
     * tick (runAndWatch) holds whatever the seed.
     */
    @Test
    void botsEvenOutTheFourTeams() {
        kit.bots(true, 8);
        Room room = kit.newRoom(1L, 2L, 3L);
        for (long account = 1; account <= 3; account++) {
            kit.join(account, room);
        }
        int[] most = new int[5];
        int baseDeaths = runAndWatch(room, 60, most);
        assertThat(most[BLUE]).as("3 humans: no bot").isZero();
        assertThat(most[RED]).isEqualTo(3);
        assertThat(most[GREEN]).isEqualTo(3);
        assertThat(most[PURPLE]).isEqualTo(3);

        assertThat(kit.reserve(room.id(), 4L, 5L).getTeam()).isEqualTo(RED);
        kit.join(4, room);
        kit.join(5, room);
        assertThat(botsOf(room, RED)).as("two bots made room at once").isLessThanOrEqualTo(1);

        assertThat(kit.reserveWith(room.id(), 1L, 6L, 7L, 8L).getTeam()).as("Blue up to all 6 seats").isEqualTo(BLUE);
        for (long account = 6; account <= 8; account++) {
            kit.join(account, room);
        }
        most = new int[5];
        baseDeaths += runAndWatch(room, 90, most);
        assertThat(most[BLUE]).isZero();
        assertThat(most[GREEN]).as("Blue has 6 humans: 6 tanks for each team").isEqualTo(6);
        assertThat(most[PURPLE]).isEqualTo(6);
        assertThat(most[RED]).isEqualTo(4);
        assertThat(baseDeaths).as("bots keep out of the three enemy bases").isZero();
    }

    /**
     * Runs the seconds and checks the number of each team in every tick; most[team] = the most bots it had at once.
     *
     * @return the deaths in a base
     */
    private int runAndWatch(Room room, int seconds, int[] most) {
        int baseDeaths = 0;
        for (int tick = 0; tick < seconds * 20; tick++) {
            kit.ticks(1);
            for (int i = 0; i < room.world().events.deathKillerKind.size(); i++) {
                if (room.world().events.deathKillerKind.get(i) == Codes.KILLER_BASE) {
                    baseDeaths++;
                }
            }
            int largest = 0;
            for (int team = BLUE; team <= PURPLE; team++) {
                largest = Math.max(largest, humansOf(room, team));
            }
            int target = Math.min(TEAMS.getSeatsPerTeam(), Math.max(largest, 8 / 4));
            for (int team = BLUE; team <= PURPLE; team++) {
                int bots = botsOf(room, team);
                assertThat(bots + humansOf(room, team)).as("team %s at tick %s", team, room.world().tick).isLessThanOrEqualTo(
                        Math.max(target, humansOf(room, team)));
                most[team] = Math.max(most[team], bots);
            }
        }
        return baseDeaths;
    }

    private static int botsOf(Room room, int team) {
        return count(room, team, true);
    }

    private static int humansOf(Room room, int team) {
        return count(room, team, false);
    }

    private static int count(Room room, int team, boolean bots) {
        World world = room.world();
        int count = 0;
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            if (tank.team == team && tank.isBot() == bots) {
                count++;
            }
        }
        return count;
    }
}
