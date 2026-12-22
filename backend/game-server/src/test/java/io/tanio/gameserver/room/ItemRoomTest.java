package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Mode;
import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.RoomMessages;
import io.tanio.game.protocol.SelfMessages;
import io.tanio.game.protocol.SelfMessages.ItemState;
import io.tanio.game.protocol.ViewMessages;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.world.Tank;
import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Equipment in a room (economy-and-shop.md §4.1, D152): the uses of the ticket, UseItem, the item states of SelfState, who gets a
 * camouflaged tank and a mine, the blast, and the uses in the life's result.
 */
class ItemRoomTest {

    private final RoomKit kit = new RoomKit();

    @Test
    void theTicketGivesUsesUpToThePerMatchLimitAndSelfStateShowsThem() {
        Room room = kit.newRoom(1L, 2L);
        FakeConnection c = join(1, room, items("MINE", 9, "SCOPE", 2, "ROCKET", 5));
        Tank tank = kit.tankOf(room, 1);

        assertThat(tank.itemsLeft).containsExactly(0, 0, 5, 0, 2);
        assertThat(tank.itemsOffered).isEqualTo(1 << Codes.ITEM_MINE | 1 << Codes.ITEM_SCOPE);
        assertThat(c.model.items).containsExactly(new ItemState(Codes.ITEM_MINE, 5, 0, 0, 0), new ItemState(Codes.ITEM_SCOPE, 2, 0, 0, 0));

        FakeConnection without = kit.join(2, room);
        assertThat(without.model.items).as("no equipment, no bit 8").isNull();
    }

    @Test
    void useItemSpendsAUseAndTheClientGetsTheTimesOnce() {
        Room room = kit.newRoom(1L);
        FakeConnection c = join(1, room, items("SCOPE", 2));
        room.command(c, 1, new ClientMessage.UseItem(Codes.ITEM_SCOPE));
        kit.ticks(1);

        assertThat(c.model.items).containsExactly(new ItemState(Codes.ITEM_SCOPE, 1, 0, 60 * 20, 25 * 20));
        int sent = itemStates(c);
        kit.ticks(40);
        assertThat(itemStates(c)).as("a countdown isn't sent again").isEqualTo(sent);

        room.command(c, 1, new ClientMessage.UseItem(Codes.ITEM_SCOPE));
        kit.ticks(1);
        assertThat(kit.tankOf(room, 1).itemsLeft[Codes.ITEM_SCOPE]).as("in the cooldown").isEqualTo(1);
        room.command(c, 1, new ClientMessage.UseItem(Codes.ITEM_MINE));
        kit.ticks(1);
        assertThat(itemStates(c)).isEqualTo(sent);

        room.command(c, 1, new ClientMessage.Leave());
        kit.ticks(1);
        LifeResult result = kit.resultsOf(1).get(0);
        assertThat(result.getItemsUsed()).containsExactly(entry("SCOPE", 1));
    }

    @Test
    void aTakeoverKeepsTheUsesLeftOfTheVisit() {
        Room room = kit.newRoom(1L);
        FakeConnection c = join(1, room, items("CAMO_NET", 3));
        room.command(c, 1, new ClientMessage.UseItem(Codes.ITEM_CAMOUFLAGE));
        kit.ticks(1);

        FakeConnection again = join(1, room, items("CAMO_NET", 3));
        assertThat(kit.tankOf(room, 1).itemsLeft[Codes.ITEM_CAMOUFLAGE]).isEqualTo(2);
        ItemState state = again.model.items.get(0);
        assertThat(state.getLeft()).isEqualTo(2);
        assertThat(state.getReadyIn()).isBetween(60 * 20 - 2, 60 * 20);
        assertThat(state.getActiveFor()).isBetween(20 * 20 - 2, 20 * 20);
    }

    @Test
    void aCamouflagedTankIsHiddenFromEnemiesButNotFromTeammates() {
        kit.mode = Mode.TEAMS2;
        Room room = kit.newRoom(1L);
        kit.reserve(room.id(), 2L);
        kit.reserve(room.id(), 3L);
        FakeConnection c1 = join(1, room, items("CAMO_NET", 3));
        FakeConnection c2 = kit.join(2, room);
        FakeConnection c3 = kit.join(3, room);
        Tank hidden = kit.tankOf(room, 1);
        Tank enemy = kit.tankOf(room, 2);
        Tank mate = kit.tankOf(room, 3);
        assertThat(hidden.team).isEqualTo(mate.team).isNotEqualTo(enemy.team);
        RoomTest.place(room, hidden, 0, 0);
        RoomTest.place(room, enemy, 0, 15);
        RoomTest.place(room, mate, 15, 0);
        kit.ticks(2);
        assertThat(c2.model.tanks).contains(hidden.id);

        room.command(c1, 1, new ClientMessage.UseItem(Codes.ITEM_CAMOUFLAGE));
        kit.ticks(1);
        assertThat(c2.model.tanks).as("the enemy lost it").doesNotContain(hidden.id);
        assertThat(c3.model.tanks).contains(hidden.id);
        assertThat(c3.model.tankFlags.get(hidden.id) & ViewMessages.TANK_FLAG_CAMOUFLAGED).isNotZero();

        kit.input(room, c1, 1, 0, 0, 0, true);
        kit.ticks(1);
        assertThat(c2.model.tanks).as("firing shows it again").contains(hidden.id);
        assertThat(c3.model.tankFlags.get(hidden.id) & ViewMessages.TANK_FLAG_CAMOUFLAGED).isZero();
    }

    @Test
    void aMineIsSeenByItsOwnerAndTheBlastByEverybodyNearby() {
        Room room = kit.newRoom(1L, 2L);
        FakeConnection c1 = join(1, room, items("MINE", 5));
        FakeConnection c2 = kit.join(2, room);
        Tank owner = kit.tankOf(room, 1);
        Tank enemy = kit.tankOf(room, 2);
        RoomTest.place(room, owner, 0, 0);
        RoomTest.place(room, enemy, 30, 0);
        kit.ticks(1);
        room.command(c1, 1, new ClientMessage.UseItem(Codes.ITEM_MINE));
        kit.ticks(1);
        RoomTest.place(room, owner, -20, 0);

        assertThat(c1.model.mines).hasSize(1).containsValue(owner.id);
        assertThat(c2.model.mines).as("an enemy's mine is hidden").isEmpty();
        room.command(c1, 1, new ClientMessage.Resync());
        kit.ticks(1);
        assertThat(c1.model.mines).as("again after a resync").hasSize(1);

        enemy.protectedNow = false;
        kit.ticks(30);
        RoomTest.place(room, enemy, 0, 0);
        kit.ticks(1);

        ViewMessages.MineBlast blast = new ViewMessages.MineBlast(owner.id, 0, 0);
        assertThat(c1.model.blasts).containsExactly(blast);
        assertThat(c2.model.blasts).containsExactly(blast);
        assertThat(c1.model.mines).as("it left the owner's view").isEmpty();
        assertThat(enemy.health).isLessThan(enemy.maxHealth);
        assertThat(c1.model.items.get(0).getLeft()).isEqualTo(4);
    }

    @Test
    void aMineKillNamesTheMineAndTheOwner() {
        Room room = kit.newRoom(1L, 2L);
        FakeConnection c1 = join(1, room, items("MINE", 5));
        FakeConnection c2 = kit.join(2, room);
        Tank owner = kit.tankOf(room, 1);
        Tank victim = kit.tankOf(room, 2);
        RoomTest.place(room, owner, 0, 0);
        RoomTest.place(room, victim, 40, 0);
        room.command(c1, 1, new ClientMessage.UseItem(Codes.ITEM_MINE));
        kit.ticks(31);
        RoomTest.place(room, owner, -20, 0);
        victim.protectedNow = false;
        victim.health = 1;
        RoomTest.place(room, victim, 0, 0);
        kit.ticks(1);

        assertThat(victim.alive).isFalse();
        List<SelfMessages.LifeEnd> ends = c2.all(SelfMessages.LifeEnd.class);
        assertThat(ends).hasSize(1);
        assertThat(ends.get(0).getKillerKind()).isEqualTo(Codes.KILLER_MINE);
        assertThat(ends.get(0).getKillerTankId()).isEqualTo(owner.id);
        assertThat(c1.all(RoomMessages.TankDeath.class)).containsExactly(new RoomMessages.TankDeath(victim.id, Codes.KILLER_MINE, owner.id));
        assertThat(kit.resultsOf(2).get(0).getKillerAccountId()).isEqualTo(1L);
        assertThat(kit.resultsOf(2).get(0).getItemsUsed()).isNull();
        assertThat(owner.kills).isEqualTo(1);
    }

    // ---------------------------------------------------------------- helpers

    private FakeConnection join(long account, Room room, Map<String, Integer> items) {
        FakeConnection connection = new FakeConnection("account " + account);
        Admission admission = kit.hello(connection, kit.ticket(account, room).items(items).build());
        assertThat(admission.isTaken()).as("admission: %s", admission.getRefuse()).isTrue();
        kit.ticks(1);
        assertThat(connection.model.welcomed).isTrue();
        return connection;
    }

    private static Map<String, Integer> items(Object... codeAndCount) {
        Map<String, Integer> items = new HashMap<>();
        for (int i = 0; i < codeAndCount.length; i += 2) {
            items.put((String) codeAndCount[i], (Integer) codeAndCount[i + 1]);
        }
        return Collections.unmodifiableMap(items);
    }

    private static Map.Entry<String, Integer> entry(String code, int count) {
        return new AbstractMap.SimpleEntry<>(code, count);
    }

    /** How many SelfState messages with item states the connection got. */
    private static int itemStates(FakeConnection c) {
        int count = 0;
        for (SelfMessages.SelfState state : c.all(SelfMessages.SelfState.class)) {
            if (state.getItems() != null) {
                count++;
            }
        }
        return count;
    }
}
