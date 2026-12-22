package io.tanio.gameserver.bot;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Codes;
import io.tanio.game.protocol.Protocol;
import io.tanio.game.result.EndReason;
import io.tanio.gameserver.sim.SimKit;
import io.tanio.gameserver.world.IntList;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.World;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Bots in a world without a room (realtime-and-rooms.md §8, movement-and-physics.md §9, D128). */
class BotsTest {

    private static final int SECOND = Protocol.TICK_RATE;
    private static final int SEATS = 20;

    private SimKit kit;
    private Bots bots;
    private int humans = 1;
    private int connected = 1;
    private int held;
    private boolean enabled = true;
    private int fillTo = 8;
    private int seats = SEATS;
    private boolean thinking = true;

    private void start(long seed, boolean withShapes) {
        kit = new SimKit(seed, withShapes);
        bots = new Bots(kit.world, kit.sim);
        kit.beforeStep = () -> {
            if (thinking) {
                bots.think();
            }
        };
        kit.afterStep = () -> bots.update(humans, connected, held, enabled, fillTo, seats);
    }

    private Tank human(double x, double z) {
        Tank tank = kit.tank(1, x, z);
        tank.protectedNow = false;
        return tank;
    }

    @Test
    void aRoomWithAHumanGetsABotEvery2To5SecondsUpToFillTo() {
        start(11, true);
        human(-150, -150);
        List<Long> joins = new ArrayList<>();
        kit.afterStep = () -> {
            bots.update(humans, connected, held, enabled, fillTo, seats);
            IntList joined = kit.world.events.joined;
            for (int i = 0; i < joined.size(); i++) {
                assertThat(kit.world.tank(joined.get(i)).isBot()).isTrue();
                joins.add(kit.world.tick);
            }
        };
        kit.ticks(40 * SECOND);

        assertThat(joins.size()).isGreaterThanOrEqualTo(7);
        assertThat(joins.get(0)).isBetween(2L * SECOND, 5L * SECOND + 1);
        for (int i = 1; i < 7; i++) {
            assertThat(joins.get(i) - joins.get(i - 1)).as("gap before join %d", i).isBetween(2L * SECOND, 5L * SECOND);
        }
        assertThat(kit.world.tankCount()).isLessThanOrEqualTo(8);
        for (Bot bot : bots.list()) {
            assertThat(bot.tank.accountId()).isZero();
            assertThat(bot.tank.profile.getTag()).isBetween(1000, 9999);
            assertThat(SimKit.DATA.getBotNames()).contains(bot.tank.profile.getNickname());
            assertThat(bot.tank.profile.hasClass(SimKit.DATA.getClasses().all().size() - 1)).isTrue();
        }
    }

    @Test
    void botsFarmShapesSpendTheirPointsAndGrow() {
        start(12, true);
        human(-190, -190);
        boolean[] farmed = new boolean[1];
        kit.beforeStep = () -> {
            bots.think();
            for (Bot bot : bots.list()) {
                farmed[0] |= bot.state == Bot.State.FARM && bot.tank.firing;
            }
        };
        kit.ticks(120 * SECOND);

        assertThat(farmed[0]).isTrue();
        int best = 0;
        int spentMost = 0;
        for (Bot bot : bots.list()) {
            best = Math.max(best, bot.tank.level);
            int spent = 0;
            for (int points : bot.tank.points) {
                spent += points;
            }
            assertThat(spent + bot.tank.unspent).isEqualTo(kit.world.battle.getLevels().skillPointsAt(bot.tank.level));
            spentMost = Math.max(spentMost, spent);
        }
        assertThat(best).isGreaterThan(5);
        assertThat(spentMost).isGreaterThan(3);
    }

    @Test
    void aBotHuntsANearTankAimsAtItAndHitsIt() {
        start(13, false);
        Tank human = human(0, 0);
        Bot bot = bots.join();
        kit.place(bot.tank, 0, 12);
        double health = human.health;
        kit.ticks(SECOND);

        assertThat(bot.state).isEqualTo(Bot.State.HUNT);
        assertThat(bot.targetTank).isEqualTo(human.id);
        assertThat(bot.tank.firing).isTrue();
        double toHuman = Math.atan2(human.x - bot.tank.x, human.z - bot.tank.z);
        assertThat(Math.abs(BotBrain.normalize(bot.aim - toHuman))).isLessThan(Math.toRadians(20));
        kit.ticks(3 * SECOND);
        assertThat(human.health).isLessThan(health);
    }

    @Test
    void aBotDoesNotSeeATankBehindItsViewBox() {
        start(14, false);
        Tank human = human(0, 0);
        Bot bot = bots.join();
        kit.place(bot.tank, 0, 28); // 28 u ahead of the human = 28 u behind the bot; a phone shows 25 u behind
        bot.nextSearchTick = kit.world.tick + 1;
        kit.ticks(1);
        assertThat(bot.state).isEqualTo(Bot.State.NORMAL);
        kit.place(bot.tank, 0, -28); // now the human is 28 u ahead of the bot
        bot.nextSearchTick = kit.world.tick + 1;
        kit.ticks(1);
        assertThat(bot.state).isEqualTo(Bot.State.HUNT);
        assertThat(bot.targetTank).isEqualTo(human.id);
    }

    @Test
    void aBotDoesNotHuntATankWithoutAConnection() {
        start(13, false);
        Tank human = human(0, 0);
        human.connected = false; // the phone lost the connection; the tank waits and can't fight back
        Bot bot = bots.join();
        kit.place(bot.tank, 0, 12);
        for (int i = 0; i < 3 * SECOND; i++) {
            kit.ticks(1);
            assertThat(bot.state).isEqualTo(Bot.State.NORMAL);
            assertThat(bot.tank.firing).isFalse();
        }

        human.connected = true;
        kit.place(bot.tank, 0, 12);
        bot.nextSearchTick = kit.world.tick + 1;
        kit.ticks(1);
        assertThat(bot.state).isEqualTo(Bot.State.HUNT);
        human.connected = false; // lost during the fight: the bot lets it go at once
        kit.ticks(1);
        assertThat(bot.state).isEqualTo(Bot.State.NORMAL);
    }

    @Test
    void aBotDoesNotSeeACamouflagedTank() {
        start(13, false);
        Tank human = human(0, 0);
        Bot bot = bots.join();
        kit.place(bot.tank, 0, 12);
        kit.ticks(SECOND / 2);
        assertThat(bot.state).isEqualTo(Bot.State.HUNT);

        human.itemsLeft[Codes.ITEM_CAMOUFLAGE] = 1;
        assertThat(kit.sim.items().use(human, Codes.ITEM_CAMOUFLAGE)).isTrue();
        kit.ticks(1);
        assertThat(bot.state).as("lost at once").isEqualTo(Bot.State.NORMAL);
        bot.nextSearchTick = kit.world.tick + 1;
        kit.ticks(1);
        assertThat(bot.state).as("not found again").isEqualTo(Bot.State.NORMAL);
        assertThat(bot.tank.firing).isFalse();
    }

    @Test
    void aBotLetsATargetGoThatLeftItsView() {
        start(13, false);
        Tank human = human(0, 0);
        Bot bot = bots.join();
        kit.place(bot.tank, 0, 12);
        kit.ticks(SECOND / 2);
        assertThat(bot.state).isEqualTo(Bot.State.HUNT);
        kit.place(human, 0, 120); // far out of its view
        kit.ticks(1);
        assertThat(bot.state).isEqualTo(Bot.State.NORMAL);
        assertThat(bot.tank.firing).isFalse();
    }

    @Test
    void theHuntBandChangesOnly1UnitBeyondItsBorder() {
        assertThat(BotBrain.huntBand(12.5, -1)).isEqualTo(1);
        assertThat(BotBrain.huntBand(12.5, 2)).as("0.5 u beyond 12").isEqualTo(2);
        assertThat(BotBrain.huntBand(13.5, 2)).isEqualTo(1);
        assertThat(BotBrain.huntBand(11.5, 1)).isEqualTo(1);
        assertThat(BotBrain.huntBand(10.9, 1)).isEqualTo(2);
        assertThat(BotBrain.huntBand(5.5, 3)).isEqualTo(3);
        assertThat(BotBrain.huntBand(4.9, 3)).isEqualTo(4);
        assertThat(BotBrain.huntBand(40, 4)).isEqualTo(0);
    }

    @Test
    void aBodyBotDrivesStraightAtItsEnemyAtEveryDistance() {
        start(13, false);
        Tank human = human(0, 0);
        human.maxHealth = 1e9;
        human.health = 1e9;
        Bot bot = bots.join();
        bot.plan = BotPlan.BODY;
        kit.place(bot.tank, 0, 7);
        for (int i = 0; i < 2 * SECOND; i++) {
            kit.ticks(1);
            if (bot.state == Bot.State.HUNT) {
                assertThat(Math.abs(bot.offset)).isLessThanOrEqualTo(Math.toRadians(10));
            }
        }
    }

    @Test
    void aBotWithLowHealthRunsAwayAndShootsBack() {
        start(15, false);
        human(0, 0);
        Bot bot = bots.join();
        kit.place(bot.tank, 0, 12);
        kit.wound(bot.tank, 10);
        kit.ticks(2 * SECOND);

        assertThat(bot.state).isEqualTo(Bot.State.RUN);
        assertThat(bot.tank.firing).isTrue();
        assertThat(Math.hypot(bot.tank.x, bot.tank.z)).isGreaterThan(14);
    }

    @Test
    void aBotWithoutATargetWandersAndTurnsBackAtTheBorder() {
        start(16, false);
        human(-150, -150);
        Bot bot = bots.join();
        double border = kit.world.rules.getTankBorder();
        kit.place(bot.tank, border - 2, 0);
        bot.heading = Math.PI / 2; // toward +x, out of the map
        kit.ticks(3 * SECOND);

        assertThat(bot.state).isEqualTo(Bot.State.NORMAL);
        assertThat(bot.tank.firing).isFalse();
        assertThat(bot.tank.x).isLessThan(border - 5);
    }

    @Test
    void aBotWithDronesAttacksFor2SecondsAndRecallsFor1() {
        start(17, false);
        Tank human = human(0, 0);
        human.maxHealth = 1e9; // the drones must not kill it, so the fight goes on
        human.health = 1e9;
        Bot bot = bots.join();
        kit.becomeClass(bot.tank, "Soultaker", 30);
        kit.place(bot.tank, 0, 20);
        int firingTicks = 0;
        for (int i = 0; i < 6 * SECOND; i++) {
            kit.ticks(1);
            firingTicks += bot.tank.firing ? 1 : 0;
        }
        assertThat(bot.state).isIn(Bot.State.HUNT, Bot.State.RUN);
        assertThat(firingTicks).isBetween(4 * SECOND - 2, 4 * SECOND + 2);
    }

    @Test
    void aDeadBotLeavesInTheTickOfItsDeath() {
        start(18, false);
        Tank human = human(0, 0);
        Bot bot = bots.join();
        thinking = false; // the bot stands still
        kit.place(bot.tank, 0, 12);
        kit.wound(bot.tank, 1);
        kit.hold(human, 0, 0, 0, true);
        World world = kit.world;
        boolean[] checked = new boolean[1];
        kit.afterStep = () -> {
            bots.update(humans, connected, held, enabled, fillTo, seats);
            if (world.events.deathVictim.contains(bot.tank.id)) {
                assertThat(world.events.left.contains(bot.tank.id)).isTrue();
                assertThat(world.tank(bot.tank.id)).isNull();
                checked[0] = true;
            }
        };
        kit.ticks(SECOND);
        assertThat(checked[0]).as("the bot died").isTrue();
        assertThat(bots.count()).isZero();
    }

    @Test
    void theSwitchOffLetsNoBotJoinAndADeadBotIsNotReplaced() {
        start(19, false);
        thinking = false; // they stand still and can't kill each other
        human(-150, -150);
        bots.join();
        Bot second = bots.join();
        enabled = false;
        kit.ticks(10 * SECOND);
        assertThat(bots.count()).isEqualTo(2);

        kit.sim.lives().end(second.tank, EndReason.KILLED, Codes.KILLER_NONE, null);
        kit.ticks(10 * SECOND);
        assertThat(bots.count()).isEqualTo(1);
    }

    @Test
    void withoutAConnectedHumanNoBotJoinsButTheBotsStay() {
        start(20, false);
        thinking = false;
        human(-150, -150);
        bots.join();
        connected = 0; // the only human lost the connection; the tank waits 30 s
        kit.ticks(20 * SECOND);
        assertThat(bots.count()).isEqualTo(1);
        connected = 1;
        kit.ticks(6 * SECOND);
        assertThat(bots.count()).isGreaterThan(1);
    }

    @Test
    void botsLeaveTheHeldSeatsFree() {
        start(20, false);
        thinking = false;
        human(-150, -150);
        held = 3; // three humans come within 30 s
        kit.ticks(60 * SECOND);
        assertThat(kit.world.tankCount()).isEqualTo(fillTo - held);
    }

    @Test
    void withoutHumansEveryBotLeavesAtOnce() {
        start(20, false);
        human(-150, -150);
        bots.join();
        bots.join();
        bots.join();
        humans = 0;
        kit.ticks(1);
        assertThat(bots.count()).isZero();
        assertThat(kit.world.events.left.size()).isEqualTo(3);
        assertThat(kit.world.tankCount()).isEqualTo(1);
    }

    @Test
    void aboveTheSeatsTheBotWithTheLowestLevelLeaves() {
        start(21, false);
        thinking = false;
        human(-150, -150);
        Bot strong = bots.join();
        Bot first = bots.join();
        Bot last = bots.join();
        strong.tank.level = 5;
        seats = 4;
        kit.ticks(10 * SECOND);
        assertThat(bots.count()).as("no join above the seats").isEqualTo(3);

        kit.tank(200, 150, 150); // a second human joins
        kit.ticks(1);
        assertThat(bots.list()).containsExactly(strong, first);
        assertThat(kit.world.tank(last.tank.id)).isNull();
    }

    @Test
    void theSameSeedGivesTheSameGame() {
        String first = play(22);
        assertThat(play(22)).isEqualTo(first);
        assertThat(play(23)).isNotEqualTo(first);
    }

    private String play(long seed) {
        humans = 1;
        start(seed, true);
        human(0, 0);
        kit.ticks(60 * SECOND);
        StringBuilder state = new StringBuilder();
        World world = kit.world;
        for (int i = 0; i < world.tankIds.size(); i++) {
            Tank tank = world.tanks[world.tankIds.get(i)];
            state.append(tank.id).append(' ').append(tank.profile.getNickname()).append(' ').append(tank.x).append(' ').append(tank.z)
                    .append(' ').append(tank.exp).append(' ').append(tank.tankClass.getId()).append('\n');
        }
        return state.toString();
    }

    @Test
    void aPlanSpendsPointsByItsWeightsAndFillsEveryStatAtTheEnd() {
        int[] points = new int[Stat.values().length];
        for (int i = 0; i < 12; i++) {
            points[BotPlan.BULLETS.nextStat(points, 10)]++;
        }
        assertThat(points).containsExactly(0, 0, 0, 2, 3, 3, 1, 3);
        int stat;
        while ((stat = BotPlan.BULLETS.nextStat(points, 10)) >= 0) {
            points[stat]++;
        }
        assertThat(points).containsOnly(10);
    }
}
