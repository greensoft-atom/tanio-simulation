package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.SelfMessages;
import io.tanio.game.result.EndReason;
import io.tanio.game.result.LifeResult;
import io.tanio.game.ticket.JoinTicket;
import io.tanio.gameserver.lobby.GameSwitches;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.time.Duration;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

/** Rooms with fake connections (realtime-and-rooms.md §4, §12 "Rooms"; game-protocol.md §2, §10). */
class RoomTest {

    private final RoomKit kit = new RoomKit();

    // ---------------------------------------------------------------- join and packets

    @Test
    void aJoinGetsTheWelcomePacketWithTheWholeStateInOrder() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);

        List<Integer> welcome = FakeConnection.types(c.packets.get(0));
        assertThat(welcome.get(0)).isEqualTo(MessageType.WELCOME);
        assertThat(welcome).containsSubsequence(MessageType.VIEW_RESET, MessageType.ROSTER_ADD, MessageType.SHAPE_ENTER,
                MessageType.SELF_STATE, MessageType.SELF_MOTION, MessageType.LIFE_START);
        assertThat(welcome.get(welcome.size() - 1)).isEqualTo(MessageType.LIFE_START);
        RoomMessages.Welcome w = (RoomMessages.Welcome) c.packets.get(0).get(0);
        assertThat(w.getRoomId()).isEqualTo(room.id());
        assertThat(w.getMode()).isEqualTo(Mode.FFA.id());
        assertThat(w.getGraceSeconds()).isEqualTo(30);
        assertThat(c.model.roster).containsEntry(w.getYourTankId(), 42L);
        SelfMessages.SelfState state = c.all(SelfMessages.SelfState.class).get(0);
        assertThat(state.getHealth()).as("all groups in the first SelfState").isNotNull();

        kit.ticks(1);
        assertThat(c.last().get(0)).isInstanceOf(RoomMessages.Tick.class);
        assertThat(((RoomMessages.Tick) c.last().get(0)).getTick()).isEqualTo(room.world().tick);
    }

    @Test
    void anotherPlayerComesIntoTheRosterAndTheView() {
        Room room = kit.newRoom(42L, 43L);
        FakeConnection a = kit.join(42, room);
        FakeConnection b = kit.join(43, room);
        Tank ta = kit.tankOf(room, 42);
        Tank tb = kit.tankOf(room, 43);
        place(room, ta, 0, 0);
        place(room, tb, 10, 0);

        kit.ticks(4);

        assertThat(a.model.roster).containsEntry(tb.id, 43L);
        assertThat(a.model.tanks).containsExactly(tb.id);
        assertThat(b.model.tanks).containsExactly(ta.id);

        place(room, tb, 150, 150);
        kit.ticks(4);
        assertThat(a.model.tanks).as("out of view").isEmpty();
    }

    @Test
    void pingGetsPongInTheNextTick() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);

        room.command(c, 42, new ClientMessage.Ping(123456));
        kit.ticks(1);

        assertThat(c.last()).contains(new RoomMessages.Pong(123456));
    }

    @Test
    void resyncSendsTheWholeViewAgain() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);
        int shapes = c.model.shapes.size();

        room.command(c, 42, new ClientMessage.Resync());
        kit.ticks(1);

        assertThat(FakeConnection.types(c.last())).contains(MessageType.VIEW_RESET, MessageType.SHAPE_ENTER);
        assertThat(c.model.shapes).hasSize(shapes);
    }

    // ---------------------------------------------------------------- the end of a life

    @Test
    void aKillEndsTheLifeWithCreditAndAResult() {
        Room room = kit.newRoom(42L, 43L);
        FakeConnection a = kit.join(42, room);
        FakeConnection b = kit.join(43, room);
        Tank shooter = kit.tankOf(room, 42);
        Tank victim = kit.tankOf(room, 43);

        killWithBullets(room, a, shooter, victim);

        SelfMessages.LifeEnd end = b.all(SelfMessages.LifeEnd.class).get(0);
        assertThat(end.getReason()).isEqualTo(EndReason.KILLED.code());
        assertThat(end.getKillerKind()).isEqualTo(Codes.KILLER_TANK);
        assertThat(end.getKillerTankId()).isEqualTo(shooter.id);
        assertThat(a.all(RoomMessages.TankDeath.class)).contains(new RoomMessages.TankDeath(victim.id, Codes.KILLER_TANK, shooter.id));
        LifeResult result = kit.resultsOf(43).get(0);
        assertThat(result.getEndReason()).isEqualTo("KILLED");
        assertThat(result.getKillerAccountId()).isEqualTo(42L);
        assertThat(result.getRoomId()).isEqualTo(room.id());
        assertThat(result.problem(kit.clock.instant())).isNull();
        assertThat(shooter.kills).isEqualTo(1);
        assertThat(kit.resultsOf(42)).isEmpty();

        room.command(b, 43, new ClientMessage.Respawn());
        kit.ticks(1);
        assertThat(victim.alive).isTrue();
        assertThat(FakeConnection.types(b.last())).contains(MessageType.LIFE_START);
    }

    @Test
    void aTakeoverContinuesTheLivingTank() {
        Room room = kit.newRoom(42L);
        FakeConnection first = kit.join(42, room);
        Tank tank = kit.tankOf(room, 42);
        kit.ticks(10);

        FakeConnection second = kit.join(42, room);

        assertThat(first.closeStatus).isEqualTo(Codes.Kick.DUPLICATE.closeStatus());
        assertThat(first.all(RoomMessages.Kick.class).get(0).getReason()).isEqualTo(Codes.Kick.DUPLICATE.code());
        assertThat(((RoomMessages.Welcome) second.packets.get(0).get(0)).getYourTankId()).isEqualTo(tank.id);
        assertThat(kit.tankOf(room, 42)).isSameAs(tank);
        assertThat(tank.alive).isTrue();
        assertThat(kit.results).isEmpty();
        assertThat(room.playerCount()).isEqualTo(1);
    }

    @Test
    void aTakeoverOfADeadTankShowsTheLastLifeEnd() {
        Room room = kit.newRoom(42L, 43L);
        FakeConnection a = kit.join(42, room);
        kit.join(43, room);
        killWithBullets(room, a, kit.tankOf(room, 42), kit.tankOf(room, 43));

        FakeConnection again = kit.join(43, room);

        List<Integer> welcome = FakeConnection.types(again.packets.get(0));
        assertThat(welcome).contains(MessageType.LIFE_END).doesNotContain(MessageType.LIFE_START);
        assertThat(kit.resultsOf(43)).hasSize(1);
    }

    @Test
    void leaveOutsideAFightEndsTheLifeAtOnce() {
        Room room = kit.newRoom(42L, 43L);
        FakeConnection a = kit.join(42, room);
        FakeConnection b = kit.join(43, room);
        int tankB = kit.tankOf(room, 43).id;

        room.command(b, 43, new ClientMessage.Leave());
        kit.ticks(1);

        assertThat(b.closeStatus).isEqualTo(Codes.CLOSE_LEAVE);
        assertThat(kit.resultsOf(43)).extracting(LifeResult::getEndReason).containsExactly("LEFT");
        assertThat(a.model.roster).doesNotContainKey(tankB);
        assertThat(kit.manager.roomOf(43)).isNull();
    }

    @Test
    void leaveInAFightWaitsTenSecondsWithoutDamage() {
        Room room = kit.newRoom(42L, 43L);
        kit.join(42, room);
        FakeConnection b = kit.join(43, room);
        Tank tb = kit.tankOf(room, 43);
        tb.lastTankDamageTick = room.world().tick; // hit by a tank just now

        room.command(b, 43, new ClientMessage.Leave());
        kit.ticks(1);
        assertThat(b.closeStatus).isEqualTo(Codes.CLOSE_LEAVE);
        assertThat(kit.resultsOf(43)).as("the tank stays in the fight").isEmpty();
        assertThat(tb.alive).isTrue();

        kit.seconds(10);
        assertThat(kit.resultsOf(43)).extracting(LifeResult::getEndReason).containsExactly("LEFT");
        assertThat(room.playerCount()).isEqualTo(1);
    }

    @Test
    void aLostConnectionKeepsTheTank30SecondsForATakeover() {
        Room room = kit.newRoom(42L, 43L);
        kit.join(42, room);
        FakeConnection b = kit.join(43, room);
        Tank tb = kit.tankOf(room, 43);

        room.connectionLost(b, 43);
        kit.seconds(29);
        assertThat(tb.alive).isTrue();
        assertThat(tb.connected).isFalse();
        FakeConnection back = kit.join(43, room);
        assertThat(kit.tankOf(room, 43)).isSameAs(tb);
        assertThat(back.closeStatus).isEqualTo(-1);

        room.connectionLost(back, 43);
        kit.seconds(31);
        assertThat(kit.resultsOf(43)).extracting(LifeResult::getEndReason).containsExactly("DISCONNECTED");
        assertThat(kit.tankOf(room, 43)).isNull();
    }

    @Test
    void anOldConnectionCantTouchTheTankAfterATakeover() {
        Room room = kit.newRoom(42L);
        FakeConnection old = kit.join(42, room);
        FakeConnection now = kit.join(42, room);

        room.connectionLost(old, 42);
        room.command(old, 42, new ClientMessage.Leave());
        kit.ticks(1);

        assertThat(kit.tankOf(room, 42).connected).isTrue();
        assertThat(now.closeStatus).isEqualTo(-1);
        assertThat(kit.results).isEmpty();
    }

    @Test
    void anIdlePlayerIsKickedAfterFiveMinutes() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);

        kit.seconds(60);
        assertThat(kit.tankOf(room, 42).idle).isTrue();
        assertThat(c.closeStatus).isEqualTo(-1);
        kit.seconds(4 * 60);

        assertThat(c.closeStatus).isEqualTo(Codes.Kick.IDLE.closeStatus());
        assertThat(kit.resultsOf(42)).extracting(LifeResult::getEndReason).containsExactly("KICKED");
        assertThat(kit.resultsOf(42).get(0).getActiveSeconds()).as("idle time doesn't count").isLessThanOrEqualTo(60);
    }

    @Test
    void aDeadPlayerIsKickedAfterTwoMinutes() {
        Room room = kit.newRoom(42L, 43L);
        FakeConnection a = kit.join(42, room);
        FakeConnection b = kit.join(43, room);
        killWithBullets(room, a, kit.tankOf(room, 42), kit.tankOf(room, 43));

        kit.seconds(2 * 60);

        assertThat(b.closeStatus).isEqualTo(Codes.Kick.IDLE.closeStatus());
        assertThat(kit.resultsOf(43)).as("only the death wrote a result").hasSize(1);
        assertThat(kit.tankOf(room, 43)).isNull();
    }

    @Test
    void aPlayerFarBehindIsKickedAsSlowAndKeepsTheTankLikeALostConnection() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);
        kit.ticks(300);

        long behind = room.world().tick - 250;
        room.input(c, 42, new ClientMessage.Input(0, (int) behind & 0xFFFF, 0, 0, 0, 0));
        kit.ticks(2);

        assertThat(c.closeStatus).isEqualTo(Codes.Kick.SLOW.closeStatus());
        assertThat(kit.tankOf(room, 42).alive).isTrue();
        kit.seconds(31);
        assertThat(kit.resultsOf(42)).extracting(LifeResult::getEndReason).containsExactly("DISCONNECTED");
    }

    @Test
    void aPlayerWhoseConnectionIsFullIsKickedAsSlow() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);

        c.writable = false;
        kit.ticks(1);

        assertThat(c.closeStatus).isEqualTo(Codes.Kick.SLOW.closeStatus());
    }

    @Test
    void theGuildOfTheTicketIsInTheRosterAndInEveryResultOfTheVisit() {
        Room room = kit.newRoom(42L, 43L);
        FakeConnection a = new FakeConnection("account 42");
        assertThat(kit.hello(a, kit.ticket(42, room).guildId(7L).guildTag("ACE").guildRole("LEADER").build()).isTaken()).isTrue();
        kit.ticks(1);
        FakeConnection b = kit.join(43, room);
        Tank member = kit.tankOf(room, 42);

        assertThat(b.model.guildTags).containsEntry(member.id, "ACE").containsEntry(kit.tankOf(room, 43).id, "");
        assertThat(a.model.guildTags).as("the own tank in the Welcome roster").containsEntry(member.id, "ACE");
        room.command(a, 42, new ClientMessage.GuildCommand(1, 0, 0, 0));
        kit.ticks(1);
        assertThat(a.all(RoomMessages.GuildOrder.class)).as("no battle commands without teams").isEmpty();

        room.command(a, 42, new ClientMessage.Leave());
        kit.ticks(1);
        assertThat(kit.resultsOf(42).get(0).getGuildId()).isEqualTo(7L);
        assertThat(kit.resultsOf(42).get(0).problem(kit.clock.instant())).isNull();
        room.command(b, 43, new ClientMessage.Leave());
        kit.ticks(1);
        assertThat(kit.resultsOf(43).get(0).getGuildId()).as("no guild").isNull();
    }

    // ---------------------------------------------------------------- reservations and Hello

    @Test
    void reservationsHoldSeatsUntilTheRoomIsFull() {
        Room room = kit.newRoom(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L, 12L, 13L, 14L, 15L, 16L, 17L, 18L);
        assertThat(kit.reserve(room.id(), 19L, 20L).isHeld()).isTrue();
        assertThat(kit.reserve(room.id(), 21L).getProblem()).isEqualTo(Reservation.Problem.ROOM_FULL);
        assertThat(kit.reserve(room.id(), 20L).isHeld()).as("a held seat needs no second seat").isTrue();

        kit.join(1, room);
        assertThat(kit.reserve(room.id(), 1L).isHeld()).as("an account with a tank needs no seat").isTrue();
        kit.seconds(1); // the status is made once per second
        assertThat(room.status().getHeld() + room.status().getHumans()).isEqualTo(20);

        kit.seconds(31);
        assertThat(room.status().getHeld()).as("unused seats are freed after 30 s").isZero();
        assertThat(kit.reserve(room.id(), 21L).isHeld()).isTrue();
    }

    @Test
    void joiningAFriendNeedsTheFriendsTankAndMayUseAllSeats() {
        Room room = kit.newRoom(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L, 12L, 13L, 14L, 15L, 16L, 17L, 18L, 19L);
        assertThat(kit.reserveWith(room.id(), 1L, 30L).getProblem()).as("the friend's seat is only held").isEqualTo(
                Reservation.Problem.FRIEND_GONE);
        kit.join(1, room);
        assertThat(kit.reserveWith(room.id(), 1L, 30L).isHeld()).as("the 20th seat, above the soft cap of 18").isTrue();
        assertThat(kit.reserveWith(room.id(), 1L, 31L).getProblem()).isEqualTo(Reservation.Problem.ROOM_FULL);
    }

    @Test
    void reservationsAreRefusedWhenTheNodeCantTakeThem() {
        RoomKit small = new RoomKit(1);
        Room room = small.newRoom(1L);
        assertThat(small.reserve(null, 2L).getProblem()).isEqualTo(Reservation.Problem.ROOM_LIMIT);
        assertThat(small.reserve("1-99", 2L).getProblem()).isEqualTo(Reservation.Problem.ROOM_GONE);

        small.manager.setSwitches(new GameSwitches(EnumSet.noneOf(Mode.class), true, 8));
        assertThat(small.reserve(room.id(), 2L).getProblem()).isEqualTo(Reservation.Problem.MODE_CLOSED);

        small.manager.setSwitches(new GameSwitches(EnumSet.of(Mode.FFA), true, 8));
        small.manager.drain(15);
        assertThat(small.reserve(room.id(), 2L).getProblem()).isEqualTo(Reservation.Problem.NODE_DRAINING);
    }

    @Test
    void aPlayerWithATankOrAHeldSeatMayComeBackWhileDrainingOrWithTheModeClosed() {
        Room room = kit.newRoom(1L, 2L);
        kit.join(1, room);
        kit.manager.setSwitches(new GameSwitches(EnumSet.noneOf(Mode.class), true, 8));
        assertThat(kit.reserve(room.id(), 1L).isHeld()).as("back to the own tank").isTrue();
        assertThat(kit.reserve(room.id(), 2L).isHeld()).as("back to the own held seat").isTrue();
        assertThat(kit.reserve(room.id(), 2L, 3L).getProblem()).as("one of them is new").isEqualTo(Reservation.Problem.MODE_CLOSED);

        kit.manager.drain(15);
        assertThat(kit.reserve(room.id(), 1L).isHeld()).isTrue();
        assertThat(kit.reserve(room.id(), 2L).isHeld()).isTrue();
        assertThat(kit.reserve(room.id(), 3L).getProblem()).isEqualTo(Reservation.Problem.NODE_DRAINING);
        assertThat(kit.reserve(null, 1L).getProblem()).as("not in a new room").isEqualTo(Reservation.Problem.NODE_DRAINING);

        FakeConnection back = kit.join(2, room);
        assertThat(back.closeStatus).as("the held seat takes the player while draining").isEqualTo(-1);
        kit.seconds(31);
        assertThat(kit.reserve(room.id(), 3L, 4L).getProblem()).isEqualTo(Reservation.Problem.NODE_DRAINING);
    }

    @Test
    void aTankMayBeTakenOverWhileDraining() {
        Room room = kit.newRoom(1L);
        FakeConnection first = kit.join(1, room);
        kit.manager.drain(15);

        FakeConnection again = kit.join(1, room);

        assertThat(first.closeStatus).isEqualTo(Codes.Kick.DUPLICATE.closeStatus());
        assertThat(again.closeStatus).isEqualTo(-1);
        assertThat(kit.tankOf(room, 1)).isNotNull();
    }

    @Test
    void aKickVoidsTheTicketsThatTheAccountGotBeforeIt() {
        Room room = kit.newRoom(1L, 2L);
        JoinTicket before = kit.ticket(1, room).build();
        kit.ticks(5); // later in the same second

        assertThat(kit.manager.kick(1, Codes.Kick.BANNED)).as("no tank yet, only a held seat").isFalse();
        JoinTicket sameSecond = kit.ticket(1, room).build();

        assertThat(refusal(kit.hello(new FakeConnection("old"), before))).isEqualTo(Codes.Refuse.TICKET_INVALID);
        assertThat(refusal(kit.hello(new FakeConnection("same"), sameSecond))).as("it may be older than the kick")
                .isEqualTo(Codes.Refuse.TICKET_INVALID);
        kit.clock.advance(Duration.ofSeconds(1));
        assertThat(kit.hello(new FakeConnection("new"), kit.ticket(1, room).build()).isTaken()).isTrue();
        assertThat(kit.hello(new FakeConnection("other"), kit.ticket(2, room).build()).isTaken()).as("other accounts").isTrue();
    }

    @Test
    void aDuplicateKickEndsTheLifeAsLeft() {
        Room room = kit.newRoom(1L);
        FakeConnection c = kit.join(1, room);

        assertThat(kit.manager.kick(1, Codes.Kick.DUPLICATE)).isTrue();
        kit.ticks(1);

        assertThat(c.closeStatus).isEqualTo(Codes.Kick.DUPLICATE.closeStatus());
        assertThat(kit.resultsOf(1)).extracting(LifeResult::getEndReason).containsExactly("LEFT");
        assertThat(kit.manager.roomOf(1)).isNull();
    }

    @Test
    void helloIsRefusedForWrongTicketsAndVersions() {
        Room room = kit.newRoom(42L);
        String good = kit.codec.sign(kit.ticket(42, room).build());

        assertThat(refusal(kit.hello(new FakeConnection("v"), good, Protocol.VERSION + 1))).isEqualTo(Codes.Refuse.VERSION);
        assertThat(refusal(kit.hello(new FakeConnection("t"), good + "x", Protocol.VERSION))).isEqualTo(Codes.Refuse.TICKET_INVALID);
        assertThat(refusal(kit.hello(new FakeConnection("n"), kit.ticket(42, room).node(2).build())))
                .isEqualTo(Codes.Refuse.WRONG_NODE);
        assertThat(refusal(kit.hello(new FakeConnection("r"), kit.ticket(42, room).roomId("1-99").build())))
                .isEqualTo(Codes.Refuse.ROOM_CLOSED);
        assertThat(kit.hello(new FakeConnection("good"), good, Protocol.VERSION).isTaken()).isTrue();
        assertThat(refusal(kit.hello(new FakeConnection("u"), good, Protocol.VERSION))).isEqualTo(Codes.Refuse.TICKET_USED);

        String late = kit.codec.sign(kit.ticket(42, room).build());
        kit.clock.advance(Duration.ofSeconds(31));
        assertThat(refusal(kit.hello(new FakeConnection("e"), late, Protocol.VERSION))).isEqualTo(Codes.Refuse.TICKET_EXPIRED);
    }

    @Test
    void aTicketForAnotherRoomEndsTheLifeInTheFirstRoom() {
        Room first = kit.newRoom(42L);
        FakeConnection c1 = kit.join(42, first);
        Room second = kit.newRoom(42L);

        FakeConnection c2 = kit.join(42, second);
        kit.ticks(1);

        assertThat(kit.tankOf(first, 42)).isNull();
        assertThat(c1.closeStatus).isEqualTo(Codes.Kick.DUPLICATE.closeStatus());
        assertThat(kit.resultsOf(42)).extracting(LifeResult::getEndReason).containsExactly("LEFT");
        assertThat(kit.manager.roomOf(42)).isSameAs(second);
        assertThat(c2.closeStatus).isEqualTo(-1);
    }

    /**
     * The end of the account's old tank in the tick of its new Hello (its 30 s ran out) takes the index entry that the Hello set
     * (step 6b): the new tank sets it again, so a kick finds it; with a newer Hello for another room it leaves at once (DUPLICATE).
     */
    @Test
    void aNewTankNamesItsRoomAgainWhenTheOldTankTookTheEntryAway() {
        Room room = kit.newRoom(42L, 43L);
        assertThat(kit.hello(new FakeConnection("new"), kit.ticket(42, room).build()).isTaken()).isTrue();
        kit.manager.accountLeft(42, room); // as the end of the old tank does in the same tick
        assertThat(kit.manager.roomOf(42)).isNull();
        kit.ticks(1);
        assertThat(kit.tankOf(room, 42)).isNotNull();
        assertThat(kit.manager.roomOf(42)).as("one tank per account: the index knows it").isSameAs(room);

        Room other = kit.newRoom(43L);
        FakeConnection late = new FakeConnection("late");
        assertThat(kit.hello(late, kit.ticket(43, room).build()).isTaken()).isTrue();
        kit.manager.accountLeft(43, room);
        assertThat(kit.manager.accountJoined(43, other)).as("a newer Hello for another room").isTrue();
        kit.ticks(1);
        assertThat(kit.tankOf(room, 43)).as("the older one keeps no tank").isNull();
        assertThat(late.closeStatus).isEqualTo(Codes.Kick.DUPLICATE.closeStatus());
        assertThat(kit.manager.roomOf(43)).isSameAs(other);
    }

    // ---------------------------------------------------------------- the end of a room

    @Test
    void anEmptyRoomClosesAfterOneMinute() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);
        room.command(c, 42, new ClientMessage.Leave());
        kit.seconds(59);
        assertThat(room.isClosed()).isFalse();

        kit.seconds(2);
        assertThat(room.isClosed()).isTrue();
        assertThat(kit.manager.room(room.id())).isNull();
        assertThat(kit.reserve(room.id(), 42L).getProblem()).isEqualTo(Reservation.Problem.ROOM_GONE);
    }

    @Test
    void aDrainSendsNoticesAndThenEndsEveryLifeWithDrain() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);

        kit.manager.drain(6);
        kit.seconds(61);
        kit.manager.everySecond();
        kit.ticks(1);
        assertThat(c.all(RoomMessages.Notice.class)).extracting(RoomMessages.Notice::getSeconds).containsExactly(299);
        assertThat(room.isClosed()).as("a room with players plays on").isFalse();

        kit.clock.advance(Duration.ofMinutes(5));
        kit.manager.everySecond();
        kit.ticks(1);

        assertThat(c.closeStatus).isEqualTo(Codes.Kick.SERVER_STOP.closeStatus());
        assertThat(kit.resultsOf(42)).extracting(LifeResult::getEndReason).containsExactly("DRAIN");
        assertThat(kit.manager.state()).isEqualTo(RoomManager.State.STOPPED);
        assertThat(room.isClosed()).isTrue();
    }

    @Test
    void aRoomStopsAfterThreeFailedTicksAndEndsTheLivesWithRoomError() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);
        World world = room.world();
        world.tankIds.addSorted(250); // a tank id without a tank: every tick fails

        kit.ticks(3);

        assertThat(room.isClosed()).isTrue();
        assertThat(c.closeStatus).isEqualTo(Codes.Kick.ROOM_CLOSED.closeStatus());
        assertThat(kit.resultsOf(42)).extracting(LifeResult::getEndReason).containsExactly("ROOM_ERROR");
        FakeConnection late = new FakeConnection("late");
        assertThat(refusal(kit.hello(late, kit.ticket(42, room).build()))).isEqualTo(Codes.Refuse.ROOM_CLOSED);
    }

    @Test
    void aFailedTickSendsEveryPlayerAWelcomeAgain() {
        Room room = kit.newRoom(42L, 43L);
        FakeConnection a = kit.join(42, room);
        FakeConnection b = kit.join(43, room);
        kit.ticks(2);
        World world = room.world();
        world.tankIds.addSorted(250); // one tick fails
        kit.ticks(1);
        world.tankIds.remove(250);

        kit.ticks(1);

        assertThat(room.isClosed()).isFalse();
        assertThat(a.all(RoomMessages.Welcome.class)).hasSize(2);
        assertThat(b.all(RoomMessages.Welcome.class)).hasSize(2);
        assertThat(a.model.roster).containsOnlyKeys(kit.tankOf(room, 42).id, kit.tankOf(room, 43).id);
    }

    @Test
    void aResyncSendsTheWholeRosterAgain() {
        Room room = kit.newRoom(42L, 43L);
        FakeConnection a = kit.join(42, room);
        kit.join(43, room);
        kit.ticks(2);
        room.command(a, 42, new ClientMessage.Resync());

        kit.ticks(1);

        assertThat(a.all(RoomMessages.ViewReset.class)).hasSize(2); // Welcome and Resync
        assertThat(a.model.roster).containsOnlyKeys(kit.tankOf(room, 42).id, kit.tankOf(room, 43).id);
    }

    @Test
    void anInputSentBeforeTheWelcomeArrivedIsNoLag() {
        Room room = kit.newRoom(42L);
        kit.seconds(15); // the tick is far from 0, so lastTick 0 would be a lag of 300 ticks
        FakeConnection c = new FakeConnection("early");
        assertThat(kit.hello(c, kit.ticket(42, room).build()).isTaken()).isTrue();
        room.input(c, 42, new ClientMessage.Input(0, 0, 0, 0, 0, 0)); // in the same packet as Hello: nothing received yet
        kit.ticks(1);
        room.input(c, 42, new ClientMessage.Input(1, 0, 0, 0, 0, 0)); // sent before the Welcome arrived

        kit.seconds(2);

        assertThat(c.all(RoomMessages.Kick.class)).isEmpty();
        assertThat(c.closeStatus).isEqualTo(-1);
    }

    @Test
    void twoHellosForTwoRoomsInOneTickLeaveOneTank() {
        Room first = kit.newRoom(42L);
        Room second = kit.newRoom(42L);
        FakeConnection a = new FakeConnection("a");
        FakeConnection b = new FakeConnection("b");
        assertThat(kit.hello(a, kit.ticket(42, first).build()).isTaken()).isTrue();
        assertThat(kit.hello(b, kit.ticket(42, second).build()).isTaken()).isTrue();

        kit.ticks(2);

        assertThat(kit.tankOf(first, 42)).isNull();
        assertThat(kit.tankOf(second, 42)).isNotNull();
        assertThat(a.all(RoomMessages.Kick.class)).extracting(RoomMessages.Kick::getReason).containsExactly(Codes.Kick.DUPLICATE.code());
        assertThat(kit.manager.kick(42, Codes.Kick.ADMIN)).isTrue();
        kit.ticks(1);
        assertThat(kit.tankOf(second, 42)).isNull();
    }

    @Test
    void aReservationThatTheCallerGaveUpHoldsNoSeat() {
        Room room = kit.newRoom(42L);
        CompletableFuture<Reservation> answer = new CompletableFuture<>();
        answer.complete(Reservation.refused(Reservation.Problem.ROOM_GONE)); // as if the 3 s were over
        room.reserve(Collections.singletonList(43L), null, null, answer);

        kit.seconds(1);

        assertThat(room.status().getHeld()).isEqualTo(1);
    }

    @Test
    void aClosedRoomStillAnswersLateMessagesForOneSecond() {
        Room room = kit.newRoom(42L);
        FakeConnection c = kit.join(42, room);
        room.stop(EndReason.DRAIN, Codes.Kick.SERVER_STOP);
        FakeConnection late = new FakeConnection("late");
        room.join(late, kit.ticket(43, room).build(), false);

        kit.ticks(2);

        assertThat(c.closeStatus).isEqualTo(Codes.Kick.SERVER_STOP.closeStatus());
        assertThat(late.all(RoomMessages.Refused.class)).extracting(RoomMessages.Refused::getCode)
                .containsExactly(Codes.Refuse.ROOM_CLOSED.code());
        kit.seconds(2);
        assertThat(room.isGone()).isTrue();
    }

    // ---------------------------------------------------------------- helpers

    private static Codes.Refuse refusal(Admission admission) {
        assertThat(admission.isTaken()).isFalse();
        return admission.getRefuse();
    }

    /** Puts the tank there and moves shapes and gems near it far away, so that nothing is in the way. */
    static void place(Room room, Tank tank, double x, double z) {
        World world = room.world();
        tank.x = x;
        tank.z = z;
        tank.vx = 0;
        tank.vz = 0;
        for (int slot = 0; slot < world.shapes.count(); slot++) {
            if (Math.abs(world.shapes.x[slot] - x) < 40 && Math.abs(world.shapes.z[slot] - z) < 40) {
                world.shapes.x[slot] = -190;
                world.shapes.z[slot] = -190 + slot % 10;
            }
        }
        for (int slot = 0; slot < world.gems.count(); slot++) {
            if (Math.abs(world.gems.x[slot] - x) < 40 && Math.abs(world.gems.z[slot] - z) < 40) {
                world.gems.x[slot] = 190;
                world.gems.z[slot] = 190;
            }
        }
        world.staticGridChanged = true;
    }

    /** The shooter stands below the victim and fires up until the victim (health 1) dies. */
    private void killWithBullets(Room room, FakeConnection shooterConnection, Tank shooter, Tank victim) {
        place(room, shooter, 0, 0);
        place(room, victim, 0, 12);
        victim.protectedNow = false;
        victim.health = 1;
        for (int i = 0; i < 60 && victim.alive; i++) {
            kit.input(room, shooterConnection, shooter.accountId(), 0, 0, 0, true);
            kit.ticks(1);
        }
        assertThat(victim.alive).as("the victim died").isFalse();
    }
}
