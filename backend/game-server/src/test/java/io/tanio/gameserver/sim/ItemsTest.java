package io.tanio.gameserver.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.tanio.game.data.BattleRules.EquipmentRules;
import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Codes;
import io.tanio.game.result.EndReason;
import io.tanio.gameserver.world.EndedLife;
import io.tanio.gameserver.world.Tank;
import io.tanio.gameserver.world.WorldEvents;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Equipment in battle (economy-and-shop.md §4.1, D152): Level Up, mines, the camouflage net and the detection scope, with their
 * uses, cooldowns and rules, and who may see a camouflaged tank or a mine.
 */
class ItemsTest {

    private static final EquipmentRules RULES = SimKit.DATA.getBattle().getEquipment();
    private static final int LEVEL_UP = Codes.ITEM_LEVEL_UP;
    private static final int MINE = Codes.ITEM_MINE;
    private static final int CAMOUFLAGE = Codes.ITEM_CAMOUFLAGE;
    private static final int SCOPE = Codes.ITEM_SCOPE;
    /** 1.5 s to arm. */
    private static final int ARM_TICKS = 30;

    // ---------------------------------------------------------------- uses and cooldowns

    @Test
    void aUseNeedsAUseLeftAndALivingTankAndCountsDown() {
        SimKit kit = emptyMap();
        Tank tank = kit.tank(1, 0, 0);
        assertThat(items(kit).use(tank, SCOPE)).as("no use in the ticket").isFalse();

        give(tank, SCOPE, 1);
        assertThat(items(kit).use(tank, 0)).isFalse();
        assertThat(items(kit).use(tank, 5)).isFalse();
        assertThat(items(kit).use(tank, SCOPE)).isTrue();
        assertThat(tank.itemsLeft[SCOPE]).isZero();
        assertThat(tank.itemsUsed[SCOPE]).isEqualTo(1);
        assertThat(items(kit).use(tank, SCOPE)).as("none left").isFalse();

        give(tank, CAMOUFLAGE, 2);
        kit.sim.lives().end(tank, EndReason.KILLED, Codes.KILLER_NONE, null);
        assertThat(items(kit).use(tank, CAMOUFLAGE)).as("dead").isFalse();
        assertThat(tank.itemsLeft[CAMOUFLAGE]).isEqualTo(2);
    }

    @Test
    void theCooldownCountsFromTheUseAndHoldsOverANewLife() {
        SimKit kit = emptyMap();
        Tank tank = kit.tank(1, 0, 0);
        give(tank, SCOPE, 3);
        assertThat(items(kit).use(tank, SCOPE)).isTrue();
        long ready = kit.world.tick + 60 * 20;
        assertThat(tank.itemReadyTick[SCOPE]).isEqualTo(ready);

        kit.sim.lives().end(tank, EndReason.KILLED, Codes.KILLER_NONE, null);
        kit.sim.lives().start(tank, 1);
        kit.ticks(60 * 20 - 1);
        assertThat(items(kit).use(tank, SCOPE)).as("one tick early").isFalse();
        kit.ticks(1);
        assertThat(items(kit).use(tank, SCOPE)).isTrue();
        assertThat(tank.itemsLeft[SCOPE]).isEqualTo(1);
    }

    // ---------------------------------------------------------------- Level Up

    @Test
    void levelUpGivesThreeLevelsOncePerLife() {
        SimKit kit = emptyMap();
        Tank tank = kit.tank(1, 0, 0);
        give(tank, LEVEL_UP, 3);
        assertThat(items(kit).use(tank, LEVEL_UP)).isTrue();
        kit.ticks(1);
        assertThat(tank.level).isEqualTo(4);
        assertThat(tank.exp).isEqualTo(SimKit.DATA.getBattle().getLevels().totalExp(4));
        assertThat(items(kit).blocked(tank, LEVEL_UP)).isTrue();
        assertThat(items(kit).use(tank, LEVEL_UP)).as("once per life").isFalse();

        kit.sim.lives().end(tank, EndReason.KILLED, Codes.KILLER_NONE, null);
        kit.sim.lives().start(tank, 1);
        assertThat(items(kit).blocked(tank, LEVEL_UP)).isFalse();
        assertThat(items(kit).use(tank, LEVEL_UP)).isTrue();
        assertThat(tank.itemsLeft[LEVEL_UP]).isEqualTo(1);
    }

    @Test
    void levelUpStopsAtItsLevelCap() {
        SimKit kit = emptyMap();
        Tank tank = kit.tank(1, 0, 0);
        give(tank, LEVEL_UP, 3);
        tank.exp = SimKit.DATA.getBattle().getLevels().totalExp(41);
        kit.ticks(1);
        assertThat(tank.level).isEqualTo(41);
        assertThat(items(kit).use(tank, LEVEL_UP)).isTrue();
        kit.ticks(1);
        assertThat(tank.level).isEqualTo(RULES.getLevelUpMaxLevel());

        kit.sim.lives().end(tank, EndReason.KILLED, Codes.KILLER_NONE, null);
        kit.sim.lives().start(tank, 42);
        assertThat(items(kit).blocked(tank, LEVEL_UP)).as("at the cap").isTrue();
        assertThat(items(kit).use(tank, LEVEL_UP)).isFalse();
        assertThat(tank.itemsLeft[LEVEL_UP]).isEqualTo(2);
    }

    // ---------------------------------------------------------------- mines

    @Test
    void aMineArmsAfterOneAndAHalfSecondsAndHurtsTheEnemiesInItsBlast() {
        SimKit kit = emptyMap();
        Tank owner = kit.tank(1, 0, 0);
        give(owner, MINE, 5);
        assertThat(items(kit).use(owner, MINE)).isTrue();
        kit.place(owner, -30, 0);
        Tank enemy = kit.tank(2, 0, 0);
        Tank near = kit.tank(3, 0, enemy.radius + RULES.getMineRadius() + 2);
        Tank far = kit.tank(4, 0, -(enemy.radius + RULES.getMineBlastRadius() + 0.5));
        kit.unprotect(enemy, near, far);

        kit.ticks(ARM_TICKS - 1);
        assertThat(kit.world.mines.size()).as("not armed yet").isEqualTo(1);
        assertThat(enemy.health).isEqualTo(enemy.maxHealth);
        List<int[]> blasts = new ArrayList<>();
        kit.afterStep = () -> collectBlasts(kit, blasts);
        kit.ticks(1);

        assertThat(kit.world.mines.size()).isZero();
        assertThat(blasts).hasSize(1);
        assertThat(blasts.get(0)).containsExactly(owner.id, 0, 0);
        assertThat(enemy.health).isCloseTo(enemy.maxHealth * 0.7, within(1e-9));
        assertThat(near.health).as("in the blast without touching it").isCloseTo(near.maxHealth * 0.7, within(1e-9));
        assertThat(far.health).isEqualTo(far.maxHealth);
        assertThat(owner.health).isEqualTo(owner.maxHealth);
    }

    @Test
    void aMineKillIsTheOwnersOnlyInTheLifeThatDroppedIt() {
        SimKit kit = emptyMap();
        Tank owner = kit.tank(1, 0, 0);
        give(owner, MINE, 5);
        items(kit).use(owner, MINE);
        kit.place(owner, -30, 0);
        Tank victim = kit.tank(2, 0, 0);
        kit.wound(victim, 5);
        List<EndedLife> ended = new ArrayList<>();
        List<int[]> deaths = new ArrayList<>();
        kit.afterStep = () -> {
            ended.addAll(kit.world.events.endedLives);
            for (int i = 0; i < kit.world.events.deathVictim.size(); i++) {
                deaths.add(new int[] {kit.world.events.deathVictim.get(i), kit.world.events.deathKillerKind.get(i),
                    kit.world.events.deathKiller.get(i)});
            }
        };
        kit.ticks(ARM_TICKS);

        assertThat(deaths).hasSize(1);
        assertThat(deaths.get(0)).containsExactly(victim.id, Codes.KILLER_MINE, owner.id);
        assertThat(ended.get(0).getKillerKind()).isEqualTo(Codes.KILLER_MINE);
        assertThat(owner.kills).isEqualTo(1);

        // the next mine of the same life, but the owner dies and lives again before it explodes
        kit.ticks(20);
        items(kit).use(owner, MINE);
        kit.place(owner, -60, 0);
        kit.sim.lives().end(owner, EndReason.KILLED, Codes.KILLER_NONE, null);
        kit.sim.lives().start(owner, 1);
        kit.place(owner, -60, 0);
        Tank second = kit.tank(3, -30, 0);
        kit.wound(second, 5);
        deaths.clear();
        kit.ticks(ARM_TICKS);
        assertThat(deaths).hasSize(1);
        assertThat(deaths.get(0)).containsExactly(second.id, Codes.KILLER_MINE, owner.id);
        assertThat(owner.kills).as("not paid to the new life").isZero();
    }

    @Test
    void atMostTwoMinesLieAtATimeAndARunsOutAfterItsTime() {
        SimKit kit = emptyMap();
        Tank owner = kit.tank(1, 0, 0);
        give(owner, MINE, 5);
        assertThat(items(kit).use(owner, MINE)).isTrue();
        assertThat(items(kit).use(owner, MINE)).as("1 s cooldown").isFalse();
        kit.ticks(20);
        assertThat(items(kit).use(owner, MINE)).isTrue();
        kit.ticks(20);
        assertThat(items(kit).blocked(owner, MINE)).isTrue();
        assertThat(items(kit).use(owner, MINE)).isFalse();
        assertThat(owner.itemsLeft[MINE]).isEqualTo(3);

        kit.ticks(90 * 20 - 40);
        assertThat(kit.world.mines.size()).as("the first ran out, the second still lies").isEqualTo(1);
        assertThat(items(kit).use(owner, MINE)).isTrue();
        kit.ticks(20);
        assertThat(kit.world.mines.size()).isEqualTo(1);
    }

    @Test
    void theMinesOfATankThatLeftTheRoomAreGone() {
        SimKit kit = emptyMap();
        Tank owner = kit.tank(1, 0, 0);
        give(owner, MINE, 5);
        items(kit).use(owner, MINE);
        kit.ticks(1);
        kit.world.removeTank(owner);
        assertThat(kit.world.mines.size()).as("at once, before the RosterRemove of the owner").isZero();
    }

    @Test
    void basesAreSafeFromMines() {
        SimKit kit = new SimKit(1, SimKit.teamsWithThings(0, 0)); // Blue's base: (−200, −200) … (−140, −140)
        Tank red = kit.teamTank(1, Codes.TEAM_RED, -150, -150);
        give(red, MINE, 5);
        assertThat(items(kit).blocked(red, MINE)).as("inside a base").isTrue();
        assertThat(items(kit).use(red, MINE)).isFalse();

        kit.place(red, -139, -150);
        assertThat(items(kit).use(red, MINE)).as("just outside").isTrue();
        kit.place(red, -120, -100);
        Tank inside = kit.teamTank(2, Codes.TEAM_BLUE, -140.5, -150); // its body touches the mine, its centre is in its base
        kit.unprotect(inside);
        kit.ticks(ARM_TICKS + 5);
        assertThat(kit.world.mines.size()).as("not triggered from inside a base").isEqualTo(1);

        Tank outside = kit.teamTank(3, Codes.TEAM_BLUE, -137.5, -150);
        kit.unprotect(outside);
        kit.ticks(1);
        assertThat(kit.world.mines.size()).isZero();
        assertThat(outside.health).isLessThan(outside.maxHealth);
        assertThat(inside.health).as("no blast into a base").isEqualTo(inside.maxHealth);
    }

    @Test
    void protectedTanksNeitherTriggerAMineNorTakeItsBlast() {
        SimKit kit = emptyMap();
        Tank owner = kit.tank(1, 0, 0);
        give(owner, MINE, 5);
        items(kit).use(owner, MINE);
        kit.place(owner, -30, 0);
        Tank fresh = kit.tank(2, 0, 0);
        fresh.protectedNow = true;
        fresh.protectionEndTick = kit.world.tick + 100_000;
        kit.ticks(ARM_TICKS + 5);
        assertThat(kit.world.mines.size()).as("a protected tank doesn't trigger it").isEqualTo(1);

        kit.place(fresh, 0, -(fresh.radius + 2));
        Tank enemy = kit.tank(3, 0, 0);
        kit.unprotect(enemy);
        kit.ticks(1);
        assertThat(kit.world.mines.size()).isZero();
        assertThat(enemy.health).isLessThan(enemy.maxHealth);
        assertThat(fresh.health).isEqualTo(fresh.maxHealth);
    }

    @Test
    void teammatesNeitherTriggerAMineNorTakeItsBlast() {
        SimKit kit = new SimKit(1, SimKit.teamsWithThings(0, 0));
        Tank owner = kit.teamTank(1, Codes.TEAM_BLUE, 0, 0);
        give(owner, MINE, 5);
        items(kit).use(owner, MINE);
        kit.place(owner, -30, 0);
        Tank mate = kit.teamTank(2, Codes.TEAM_BLUE, 0, 0);
        kit.unprotect(mate);
        kit.ticks(ARM_TICKS + 5);
        assertThat(kit.world.mines.size()).as("a teammate doesn't trigger it").isEqualTo(1);

        kit.place(mate, 0, -(mate.radius + 2));
        Tank enemy = kit.teamTank(3, Codes.TEAM_RED, 0, 0);
        kit.unprotect(enemy);
        kit.ticks(1);
        assertThat(kit.world.mines.size()).isZero();
        assertThat(enemy.health).isLessThan(enemy.maxHealth);
        assertThat(mate.health).isEqualTo(mate.maxHealth);
    }

    // ---------------------------------------------------------------- camouflage

    @Test
    void theCamouflageSlowsTheTankAndEndsAfterItsTime() {
        SimKit kit = emptyMap();
        Tank tank = kit.tank(1, 0, 0);
        double speed = tank.stat(Stat.MOVEMENT_SPEED);
        give(tank, CAMOUFLAGE, 3);
        assertThat(items(kit).use(tank, CAMOUFLAGE)).isTrue();
        assertThat(tank.camouflaged).isTrue();
        assertThat(tank.stat(Stat.MOVEMENT_SPEED)).isCloseTo(speed * RULES.getCamouflageSpeedFactor(), within(1e-9));

        kit.ticks(20 * 20 - 1);
        assertThat(tank.camouflaged).isTrue();
        kit.ticks(1);
        assertThat(tank.camouflaged).isFalse();
        assertThat(tank.stat(Stat.MOVEMENT_SPEED)).isCloseTo(speed, within(1e-9));
        assertThat(items(kit).use(tank, CAMOUFLAGE)).as("60 s cooldown from the use").isFalse();
    }

    @Test
    void takingAGemEndsTheCamouflage() {
        SimKit kit = new SimKit(1, SimKit.withThings(0, 1));
        Tank tank = kit.tank(1, 0, 0);
        kit.putGem(0, 0, 30);
        give(tank, CAMOUFLAGE, 3);
        items(kit).use(tank, CAMOUFLAGE);
        kit.ticks(1);
        assertThat(tank.camouflaged).isTrue();

        kit.place(tank, 0, 30);
        kit.ticks(1);
        assertThat(tank.gems).isEqualTo(1);
        assertThat(tank.camouflaged).as("GemLeave names the tank").isFalse();
    }

    @Test
    void aBlastEndsTheCamouflageOfItsVictimInTheSameTick() {
        SimKit kit = emptyMap();
        Tank owner = kit.tank(1, 0, 0);
        give(owner, MINE, 5);
        items(kit).use(owner, MINE);
        kit.place(owner, -30, 0);
        Tank victim = kit.tank(2, 0, 20);
        kit.unprotect(victim);
        give(victim, CAMOUFLAGE, 3);
        items(kit).use(victim, CAMOUFLAGE);
        kit.ticks(ARM_TICKS);
        assertThat(victim.camouflaged).isTrue();

        kit.place(victim, 0, 0);
        kit.ticks(1);
        assertThat(victim.health).isLessThan(victim.maxHealth);
        assertThat(victim.camouflaged).isFalse();
    }

    @Test
    void firingEndsTheCamouflage() {
        SimKit kit = emptyMap();
        Tank tank = kit.tank(1, 0, 0);
        give(tank, CAMOUFLAGE, 3);
        items(kit).use(tank, CAMOUFLAGE);
        kit.ticks(10);
        assertThat(tank.camouflaged).isTrue();
        kit.hold(tank, 0, 0, 0, true);
        kit.ticks(1);
        assertThat(tank.camouflaged).isFalse();
    }

    @Test
    void takingOrDealingDamageEndsTheCamouflage() {
        SimKit kit = emptyMap();
        Tank target = kit.tank(1, 0, 20);
        Tank shooter = kit.tank(2, 0, 0);
        kit.unprotect(target, shooter);
        give(target, CAMOUFLAGE, 3);
        give(shooter, CAMOUFLAGE, 3);
        kit.hold(shooter, 0, 0, 0, true);
        kit.ticks(1);
        kit.hold(shooter, 0, 0, 0, false);
        items(kit).use(target, CAMOUFLAGE);
        items(kit).use(shooter, CAMOUFLAGE);
        kit.ticks(1);
        assertThat(target.camouflaged).isTrue();
        assertThat(shooter.camouflaged).as("the button is up again").isTrue();

        for (int i = 0; i < 100 && target.health == target.maxHealth; i++) {
            kit.ticks(1);
        }
        assertThat(target.health).as("the bullet hit").isLessThan(target.maxHealth);
        assertThat(target.camouflaged).as("took damage").isFalse();
        assertThat(shooter.camouflaged).as("dealt damage").isFalse();
    }

    // ---------------------------------------------------------------- who sees what

    @Test
    void onlyTeammatesAndAScopeNearbySeeACamouflagedTank() {
        SimKit kit = new SimKit(1, SimKit.teamsWithThings(0, 0));
        Tank hidden = kit.teamTank(1, Codes.TEAM_BLUE, 0, 0);
        Tank mate = kit.teamTank(2, Codes.TEAM_BLUE, 10, 0);
        Tank enemy = kit.teamTank(3, Codes.TEAM_RED, 30, 0);
        Tank farEnemy = kit.teamTank(4, Codes.TEAM_RED, 0, RULES.getScopeRange() + 1);
        give(hidden, CAMOUFLAGE, 3);
        give(enemy, SCOPE, 3);
        give(farEnemy, SCOPE, 3);
        items(kit).use(enemy, SCOPE);
        items(kit).use(farEnemy, SCOPE);
        kit.ticks(24 * 20);
        assertThat(items(kit).sees(enemy, hidden)).isTrue();
        items(kit).use(hidden, CAMOUFLAGE);

        assertThat(items(kit).sees(mate, hidden)).isTrue();
        assertThat(items(kit).sees(enemy, hidden)).as("the scope, 30 u away").isTrue();
        assertThat(items(kit).sees(farEnemy, hidden)).as("beyond the scope's range").isFalse();
        kit.ticks(20);
        assertThat(hidden.camouflaged).isTrue();
        assertThat(items(kit).sees(enemy, hidden)).as("the scope ran out").isFalse();
        assertThat(items(kit).sees(mate, hidden)).isTrue();
    }

    @Test
    void aMineIsSeenByItsOwnerTeammatesAndAScopeNearby() {
        SimKit kit = new SimKit(1, SimKit.teamsWithThings(0, 0));
        Tank owner = kit.teamTank(1, Codes.TEAM_BLUE, 0, 0);
        Tank mate = kit.teamTank(2, Codes.TEAM_BLUE, 10, 0);
        Tank enemy = kit.teamTank(3, Codes.TEAM_RED, 30, 0);
        give(owner, MINE, 5);
        give(enemy, SCOPE, 3);
        items(kit).use(owner, MINE);

        assertThat(items(kit).seesMine(owner, 0)).isTrue();
        assertThat(items(kit).seesMine(mate, 0)).isTrue();
        assertThat(items(kit).seesMine(enemy, 0)).isFalse();
        items(kit).use(enemy, SCOPE);
        assertThat(items(kit).seesMine(enemy, 0)).isTrue();
        kit.sim.lives().end(enemy, EndReason.KILLED, Codes.KILLER_NONE, null);
        assertThat(items(kit).seesMine(enemy, 0)).as("a dead tank's scope sees nothing").isFalse();
    }

    // ---------------------------------------------------------------- the end of a life

    @Test
    void effectsEndWithTheLifeAndTheUsesOfTheLifeAreInItsEnd() {
        SimKit kit = emptyMap();
        Tank tank = kit.tank(1, 0, 0);
        give(tank, CAMOUFLAGE, 3);
        give(tank, SCOPE, 3);
        give(tank, LEVEL_UP, 3);
        items(kit).use(tank, CAMOUFLAGE);
        items(kit).use(tank, SCOPE);
        items(kit).use(tank, LEVEL_UP);
        kit.ticks(1);

        EndedLife life = kit.sim.lives().end(tank, EndReason.KILLED, Codes.KILLER_NONE, null);
        assertThat(life.getItemsUsed()).containsExactly(0, 1, 0, 1, 1);
        assertThat(tank.scopeEndTick).as("no scope on the death screen").isZero();
        kit.ticks(1);
        assertThat(tank.camouflaged).isFalse();

        kit.sim.lives().start(tank, 1);
        assertThat(tank.scopeEndTick).isZero();
        assertThat(tank.levelUpUsedInLife).isFalse();
        assertThat(tank.itemsUsed).containsOnly(0);
        assertThat(tank.itemsLeft).containsExactly(0, 2, 0, 2, 2);
    }

    // ---------------------------------------------------------------- helpers

    private static SimKit emptyMap() {
        return new SimKit(1, SimKit.withThings(0, 0));
    }

    private static ItemSystem items(SimKit kit) {
        return kit.sim.items();
    }

    private static void give(Tank tank, int item, int count) {
        tank.itemsLeft[item] = count;
        tank.itemsOffered |= 1 << item;
    }

    /** {owner, x, z} of the blasts of this tick. */
    private static void collectBlasts(SimKit kit, List<int[]> blasts) {
        WorldEvents e = kit.world.events;
        for (int i = 0; i < e.blastOwner.size(); i++) {
            blasts.add(new int[] {e.blastOwner.get(i), e.blastX.get(i), e.blastZ.get(i)});
        }
    }
}
