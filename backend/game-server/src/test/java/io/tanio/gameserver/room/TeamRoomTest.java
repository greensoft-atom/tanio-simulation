package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.Values;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A room of 2 Teams (game-modes.md §6, D142, D150): which team a seat gets, what the client sees, chat and bots per team. */
class TeamRoomTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final ModeRules.Teams TEAMS = SimKit.DATA.mode(Mode.TEAMS2).getTeams();

    private final RoomKit kit = new RoomKit();

    TeamRoomTest() {
        kit.mode = Mode.TEAMS2;
    }

    @Test
    void newPlayersGoToTheTeamWithFewerPlayersAndAPartyStaysTogether() {
        Reservation first = kit.reserve(null, 1L);
        assertThat(first.getTeam()).as("a tie: the lower id").isEqualTo(BLUE);
        String room = first.getRoomId();

        assertThat(kit.reserve(room, 2L).getTeam()).isEqualTo(RED);
        assertThat(kit.reserve(room, 3L).getTeam()).isEqualTo(BLUE);
        assertThat(kit.reserve(room, 4L, 5L).getTeam()).isEqualTo(RED);
        assertThat(kit.reserve(room, 6L, 7L, 8L).getTeam()).as("2 Blue, 3 Red").isEqualTo(BLUE);
        assertThat(kit.reserve(room, 3L).getTeam()).as("a held seat keeps its team").isEqualTo(BLUE);
    }

    @Test
    void theSoftCapOfATeamLeavesTheLastSeatsToFriends() {
        String room = kit.reserve(null, 1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L).getRoomId();
        assertThat(kit.reserve(room, 11L, 12L, 13L, 14L, 15L, 16L, 17L, 18L).getTeam()).isEqualTo(RED);

        assertThat(kit.reserve(room, 21L, 22L).getProblem()).as("a party of 2 fits in no team below 9")
                .isEqualTo(Reservation.Problem.ROOM_FULL);
        assertThat(kit.reserve(room, 21L).getTeam()).isEqualTo(BLUE);
        assertThat(kit.reserve(room, 22L).getTeam()).isEqualTo(RED);
        assertThat(kit.reserve(room, 23L).getProblem()).as("18 of 20: the soft cap").isEqualTo(Reservation.Problem.ROOM_FULL);
    }

    @Test
    void joiningAFriendTakesTheFriendsTeamUpToAllItsSeats() {
        Room room = kit.newRoom(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L);
        kit.join(1, room);
        assertThat(kit.tankOf(room, 1).team).isEqualTo(BLUE);

        Reservation friend = kit.reserveWith(room.id(), 1L, 50L);
        assertThat(friend.getTeam()).as("the 10th seat of Blue, above its soft cap").isEqualTo(BLUE);
        assertThat(kit.reserveWith(room.id(), 1L, 51L).getProblem()).isEqualTo(Reservation.Problem.ROOM_FULL);
        assertThat(kit.reserve(room.id(), 52L).getTeam()).isEqualTo(RED);
    }

    @Test
    void aPartyWithAMemberHereAlreadyJoinsThatMembersTeam() {
        Room room = kit.newRoom(1L);
        assertThat(kit.reserve(room.id(), 2L).getTeam()).isEqualTo(RED);
        kit.join(2, room);

        assertThat(kit.reserve(room.id(), 3L, 2L).getTeam()).as("a tie would give Blue").isEqualTo(RED);
    }

    @Test
    void joiningAFriendMovesTheJoinersHeldSeatToTheFriendsTeam() {
        Room room = kit.newRoom(1L);
        kit.join(1, room);
        assertThat(kit.reserve(room.id(), 2L).getTeam()).isEqualTo(RED);

        assertThat(kit.reserveWith(room.id(), 1L, 2L).getTeam()).isEqualTo(BLUE);
        kit.join(2, room);
        assertThat(kit.tankOf(room, 2).team).isEqualTo(BLUE);
    }

    @Test
    void aTankNeverChangesItsTeam() {
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        kit.join(1, room);
        kit.join(2, room);

        assertThat(kit.reserveWith(room.id(), 1L, 2L).getProblem()).as("joining a friend on the other team")
                .isEqualTo(Reservation.Problem.ROOM_FULL);
        assertThat(kit.reserve(room.id(), 1L, 2L).getProblem()).as("a party with tanks on both teams")
                .isEqualTo(Reservation.Problem.ROOM_FULL);
        assertThat(kit.reserve(room.id(), 2L).getTeam()).as("returning to the own tank").isEqualTo(RED);
    }

    @Test
    void heldSeatsOnTwoTeamsMoveTogetherForAParty() {
        Room room = kit.newRoom(1L);
        assertThat(kit.reserve(room.id(), 2L).getTeam()).isEqualTo(RED);

        assertThat(kit.reserve(room.id(), 1L, 2L).getTeam()).isEqualTo(BLUE);
        kit.join(1, room);
        kit.join(2, room);
        assertThat(kit.tankOf(room, 2).team).isEqualTo(BLUE);
        kit.seconds(1);
        assertThat(room.status().getTeams()).containsExactly(new RoomStatus.TeamCount(BLUE, 2, 0, 0), new RoomStatus.TeamCount(RED, 0, 0, 0));
    }

    @Test
    void theBattleLevelsOfTheHumansBreakATie() {
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        kit.join(1, room);
        kit.join(2, room);
        kit.tankOf(room, 1).level = 30;

        assertThat(kit.reserve(room.id(), 3L).getTeam()).isEqualTo(RED);
    }

    @Test
    void aGuildLeaderOrViceCommandsOnlyTheGuildMatesOfItsTeam() {
        Room room = kit.newRoom(1L);
        for (long account = 2; account <= 5; account++) {
            kit.reserve(room.id(), account);
        }
        FakeConnection leader = joinGuild(room, 1, 7L, "LEADER");
        FakeConnection enemyMate = joinGuild(room, 2, 7L, "MEMBER");
        FakeConnection mate = joinGuild(room, 3, 7L, "MEMBER");
        FakeConnection vice = joinGuild(room, 4, 7L, "VICE");
        FakeConnection stranger = joinGuild(room, 5, 8L, "LEADER");
        assertThat(kit.tankOf(room, 1).team).isEqualTo(BLUE);
        assertThat(kit.tankOf(room, 2).team).isEqualTo(RED);
        assertThat(kit.tankOf(room, 3).team).isEqualTo(BLUE);
        assertThat(kit.tankOf(room, 4).team).isEqualTo(RED);
        assertThat(kit.tankOf(room, 5).team).isEqualTo(BLUE);
        int point = ClientMessage.GuildCommand.FLAG_POINT;

        room.command(leader, 1, new ClientMessage.GuildCommand(1, point, Values.pos(-12.5), Values.pos(40)));
        room.command(mate, 3, new ClientMessage.GuildCommand(4, 0, 0, 0));
        room.command(vice, 4, new ClientMessage.GuildCommand(6, 0, Values.pos(30), Values.pos(30)));
        room.command(stranger, 5, new ClientMessage.GuildCommand(5, point, Values.pos(400), Values.pos(-400)));
        room.command(leader, 1, new ClientMessage.GuildCommand(0, 0, 0, 0));
        kit.ticks(1);

        RoomMessages.GuildOrder attack = new RoomMessages.GuildOrder(kit.tankOf(room, 1).id, 1, point, Values.pos(-12.5), Values.pos(40));
        RoomMessages.GuildOrder retreat = new RoomMessages.GuildOrder(kit.tankOf(room, 4).id, 6, 0, 0, 0);
        int edge = Values.pos(SimKit.DATA.mode(Mode.TEAMS2).getMapHalfSize());
        assertThat(leader.all(RoomMessages.GuildOrder.class)).as("the sender sees its own").containsExactly(attack);
        assertThat(mate.all(RoomMessages.GuildOrder.class)).as("a member can't command").containsExactly(attack);
        assertThat(enemyMate.all(RoomMessages.GuildOrder.class)).as("the same guild on the other team: only its own team's")
                .containsExactly(retreat);
        assertThat(vice.all(RoomMessages.GuildOrder.class)).as("without the flag no point").containsExactly(retreat);
        assertThat(stranger.all(RoomMessages.GuildOrder.class)).as("another guild; a point outside the map is at its edge")
                .containsExactly(new RoomMessages.GuildOrder(kit.tankOf(room, 5).id, 5, point, edge, -edge));

        FakeConnection demoted = joinGuild(room, 1, 7L, "MEMBER");
        FakeConnection promoted = joinGuild(room, 3, 7L, "VICE");
        FakeConnection otherGuild = joinGuild(room, 5, 9L, "LEADER");
        room.command(demoted, 1, new ClientMessage.GuildCommand(2, 0, 0, 0));
        room.command(promoted, 3, new ClientMessage.GuildCommand(3, 0, 0, 0));
        room.command(otherGuild, 5, new ClientMessage.GuildCommand(4, 0, 0, 0));
        kit.ticks(1);
        assertThat(demoted.all(RoomMessages.GuildOrder.class)).as("a takeover: the role of the new ticket counts, the guild stays")
                .containsExactly(new RoomMessages.GuildOrder(kit.tankOf(room, 3).id, 3, 0, 0, 0));
        assertThat(otherGuild.all(RoomMessages.GuildOrder.class)).as("a leader of another guild than the tank shows").isEmpty();
    }

    private FakeConnection joinGuild(Room room, long account, long guildId, String role) {
        FakeConnection connection = new FakeConnection("account " + account);
        assertThat(kit.hello(connection, kit.ticket(account, room).guildId(guildId).guildTag("G" + guildId).guildRole(role).build())
                .isTaken()).isTrue();
        kit.ticks(1);
        return connection;
    }

    @Test
    void theTankGetsTheTeamOfItsSeatAndTheClientsSeeTeamsAndBases() {
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        FakeConnection c1 = kit.join(1, room);
        FakeConnection c2 = kit.join(2, room);
        Tank blue = kit.tankOf(room, 1);
        Tank red = kit.tankOf(room, 2);

        assertThat(blue.team).isEqualTo(BLUE);
        assertThat(red.team).isEqualTo(RED);
        assertThat(TEAMS.base(BLUE).contains(blue.x, blue.z)).as("a life starts in the own base").isTrue();
        assertThat(TEAMS.base(RED).contains(red.x, red.z)).isTrue();
        assertThat(c1.model.welcome.getTeam()).isEqualTo(BLUE);
        assertThat(c2.model.welcome.getTeam()).isEqualTo(RED);
        assertThat(c1.model.welcome.getBases()).hasSize(2);
        RoomMessages.Welcome.Base base = c1.model.welcome.getBases().get(0);
        assertThat(base.getTeam()).isEqualTo(BLUE);
        assertThat(base.getMinX()).isEqualTo(Values.pos(-200));
        assertThat(base.getMaxZ()).isEqualTo(Values.pos(-140));
        assertThat(c1.model.teams.get(red.id)).isEqualTo(RED);
        assertThat(c2.model.teams.get(blue.id)).isEqualTo(BLUE);

        FakeConnection again = kit.join(1, room);
        assertThat(kit.tankOf(room, 1)).as("a takeover keeps the tank and its team").isSameAs(blue);
        assertThat(again.model.welcome.getTeam()).isEqualTo(BLUE);
    }

    @Test
    void withoutTeamsTheTeamIsNoneAndThereAreNoBases() {
        kit.mode = Mode.FFA;
        Reservation r = kit.reserve(null, 1L);
        assertThat(r.getTeam()).isEqualTo(Codes.TEAM_NONE);
        Room room = kit.manager.room(r.getRoomId());
        FakeConnection c = kit.join(1, room);

        assertThat(c.model.welcome.getTeam()).isEqualTo(Codes.TEAM_NONE);
        assertThat(c.model.welcome.getBases()).isEmpty();
        kit.seconds(1);
        assertThat(room.status().getTeams()).isEmpty();
    }

    @Test
    void theStatusCountsEveryTeam() {
        Room room = kit.newRoom(1L, 2L);
        kit.reserve(room.id(), 3L);
        kit.join(1, room);
        kit.seconds(1);

        List<RoomStatus.TeamCount> teams = room.status().getTeams();
        assertThat(teams).containsExactly(new RoomStatus.TeamCount(BLUE, 1, 0, 1), new RoomStatus.TeamCount(RED, 0, 0, 1));
    }

    @Test
    void teamChatGoesOnlyToTheTeamRoomChatAndEmotesToEverybody() {
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        kit.reserve(room.id(), 3L);
        FakeConnection c1 = kit.join(1, room);
        FakeConnection c2 = kit.join(2, room);
        FakeConnection c3 = kit.join(3, room);
        int t1 = kit.tankOf(room, 1).id;
        int t2 = kit.tankOf(room, 2).id;
        int t3 = kit.tankOf(room, 3).id;

        room.command(c1, 1, new ClientMessage.QuickChat(Codes.CHANNEL_TEAM, 7));
        room.command(c2, 2, new ClientMessage.QuickChat(Codes.CHANNEL_ROOM, 8));
        room.command(c3, 3, new ClientMessage.Emote(5));
        room.command(c3, 3, new ClientMessage.QuickChat(Codes.CHANNEL_ROOM, 0));
        kit.ticks(1);

        RoomMessages.Chat team = new RoomMessages.Chat(t1, Codes.CHANNEL_TEAM, 7);
        RoomMessages.Chat all = new RoomMessages.Chat(t2, Codes.CHANNEL_ROOM, 8);
        assertThat(c1.model.chats).containsExactly(team, all);
        assertThat(c3.model.chats).as("Blue, like the speaker").containsExactly(team, all);
        assertThat(c2.model.chats).containsExactly(all);
        for (FakeConnection c : new FakeConnection[] {c1, c2, c3}) {
            assertThat(c.model.emotes).containsExactly(new RoomMessages.TankEmote(t3, 5));
        }
    }

    @Test
    void withoutTeamsTeamChatIsDropped() {
        kit.mode = Mode.FFA;
        Room room = kit.newRoom(1L);
        FakeConnection c = kit.join(1, room);

        room.command(c, 1, new ClientMessage.QuickChat(Codes.CHANNEL_TEAM, 7));
        room.command(c, 1, new ClientMessage.QuickChat(Codes.CHANNEL_ROOM, 9));
        kit.ticks(1);

        assertThat(c.model.chats).extracting(RoomMessages.Chat::getPhraseId).containsExactly(9);
    }

    @Test
    void aLifeResultNamesTheTeam() {
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        kit.join(1, room);
        kit.join(2, room);
        kit.manager.kick(1, Codes.Kick.ADMIN);
        kit.manager.kick(2, Codes.Kick.ADMIN);
        kit.ticks(2);

        assertThat(kit.resultsOf(1)).extracting(LifeResult::getTeam).containsExactly(BLUE);
        assertThat(kit.resultsOf(2)).extracting(LifeResult::getTeam).containsExactly(RED);
    }

    /**
     * fill-to 8: each team gets max(the larger team's humans and held seats, 4) tanks, up to 10; a new human takes the place of a
     * bot of the own team at once, and no bot walks into an enemy base.
     */
    @Test
    void botsEvenOutTheTeams() {
        kit.bots(true, 8);
        Room room = kit.newRoom(1L, 2L, 3L);
        kit.join(1, room);
        kit.join(2, room);
        kit.join(3, room);
        int[] most = new int[3];
        int baseDeaths = runAndWatch(room, 60, most);
        assertThat(most[BLUE]).as("3 humans and 1 bot").isEqualTo(1);
        assertThat(most[RED]).isEqualTo(4);

        assertThat(kit.reserve(room.id(), 4L, 5L).getTeam()).isEqualTo(RED);
        kit.join(4, room);
        kit.join(5, room);
        assertThat(botsOf(room, RED)).as("two bots made room at once").isLessThanOrEqualTo(2);

        assertThat(kit.reserve(room.id(), 6L, 7L, 8L, 9L, 10L, 11L).getTeam()).isEqualTo(RED);
        for (long account = 6; account <= 11; account++) {
            kit.join(account, room);
        }
        most = new int[3];
        baseDeaths += runAndWatch(room, 90, most);
        assertThat(most[RED]).isZero();
        assertThat(most[BLUE]).as("Red has 8 humans: Blue gets 5 bots").isEqualTo(5);
        assertThat(baseDeaths).as("bots keep out of enemy bases").isZero();
    }

    /** Runs the seconds; most[team] = the most bots that team had at once. @return the deaths in a base */
    private int runAndWatch(Room room, int seconds, int[] most) {
        int baseDeaths = 0;
        for (int tick = 0; tick < seconds * 20; tick++) {
            kit.ticks(1);
            for (int i = 0; i < room.world().events.deathKillerKind.size(); i++) {
                if (room.world().events.deathKillerKind.get(i) == Codes.KILLER_BASE) {
                    baseDeaths++;
                }
            }
            int target = Math.min(TEAMS.getSeatsPerTeam(), Math.max(Math.max(humansOf(room, BLUE), humansOf(room, RED)), 8 / 2));
            for (int team = BLUE; team <= RED; team++) {
                int bots = botsOf(room, team);
                assertThat(bots + humansOf(room, team)).as("team %s at tick %s", team, room.world().tick).isLessThanOrEqualTo(target);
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
