package io.tanio.gameserver.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.data.Stat;
import io.tanio.game.protocol.Codes;
import io.tanio.gameserver.world.Gems;
import io.tanio.gameserver.world.Shapes;
import io.tanio.gameserver.world.Tank;
import org.junit.jupiter.api.Test;

/**
 * 4 Teams in the simulation (game-modes.md §7, D162): the code of 2 Teams (TeamsTest) with four teams, a base in each corner of a
 * map of 480 × 480.
 */
class FourTeamsTest {

    private static final int BLUE = Codes.TEAM_BLUE;
    private static final int RED = Codes.TEAM_RED;
    private static final int GREEN = Codes.TEAM_GREEN;
    private static final int PURPLE = Codes.TEAM_PURPLE;
    private static final int[] ALL = {BLUE, RED, GREEN, PURPLE};
    private static final ModeRules RULES = SimKit.DATA.mode(Mode.TEAMS4);
    private static final ModeRules.Teams TEAMS = RULES.getTeams();

    @Test
    void theMapHasABaseInEachCorner() {
        assertThat(RULES.getMapHalfSize()).isEqualTo(240);
        assertThat(RULES.getSeats()).isEqualTo(24);
        assertThat(TEAMS.count()).isEqualTo(4);
        assertCorner(BLUE, -1, -1);
        assertCorner(RED, 1, 1);
        assertCorner(GREEN, -1, 1);
        assertCorner(PURPLE, 1, -1);
    }

    @Test
    void aBulletFliesThroughATeammateAndHitsAnEnemyOfAnyOtherTeam() {
        for (int enemyTeam : new int[] {BLUE, RED, PURPLE}) {
            SimKit kit = emptyMap();
            Tank shooter = kit.teamTank(1, GREEN, 0, 0);
            Tank mate = kit.teamTank(2, GREEN, 0, 15);
            Tank enemy = kit.teamTank(3, enemyTeam, 0, 30);
            kit.unprotect(mate, enemy);
            kit.hold(shooter, 0, 0, 0, true);
            kit.ticks(1);
            kit.release(shooter);
            kit.ticks(80);

            assertThat(mate.health).as("Green").isEqualTo(60);
            assertThat(enemy.health).as("team %d", enemyTeam).isCloseTo(53, within(1e-9));
        }
    }

    /** Each base hurts each of the other three teams and heals its own, like the two of 2 Teams. */
    @Test
    void everyBaseHurtsTheOtherTeamsAndHealsItsOwn() {
        for (int team : ALL) {
            for (int other : ALL) {
                if (other == team) {
                    continue;
                }
                SimKit kit = emptyMap();
                ModeRules.Base base = TEAMS.base(team);
                double x = (base.getMinX() + base.getMaxX()) / 2;
                double z = (base.getMinZ() + base.getMaxZ()) / 2;
                Tank owner = kit.teamTank(1, team, x - 20, z);
                Tank intruder = kit.teamTank(2, other, x + 20, z);
                kit.unprotect(intruder);
                kit.wound(owner, 30);
                kit.ticks(20);

                assertThat(intruder.health).as("team %d in the base of %d", other, team)
                        .isCloseTo(60 * (1 - TEAMS.getBaseDamagePerSecond()), within(1e-6));
                assertThat(owner.health).as("team %d at home", team).isCloseTo(30 + 60 * TEAMS.getBaseHealPerSecond(), within(1e-6));
            }
        }
    }

    /** The Green base (−240, 180) … (−180, 240), a corner that 2 Teams doesn't have: a shot from outside ends at its border. */
    @Test
    void aBulletEndsAtTheBorderOfTheGreenBase() {
        SimKit kit = emptyMap();
        Tank shooter = kit.teamTank(1, PURPLE, -165, 200);
        Tank target = kit.teamTank(2, GREEN, -190, 200);
        kit.unprotect(target);
        kit.hold(shooter, 0, 0, 270, true);
        kit.ticks(1);
        kit.release(shooter);
        int ends = 0;
        int endX = 0;
        for (int i = 0; i < 40; i++) {
            kit.ticks(1);
            for (int e = 0; e < kit.world.events.bulletEndId.size(); e++) {
                ends++;
                endX = kit.world.events.bulletEndX.get(e);
            }
        }

        assertThat(ends).isEqualTo(1);
        assertThat(endX).as("x where it ended: the border at −180, give or take one tick of flight").isBetween(-181, -170);
        assertThat(target.health).isEqualTo(60);
    }

    @Test
    void everyLifeStartsInTheOwnBase() {
        SimKit kit = new SimKit(7, RULES);
        for (int i = 1; i <= 24; i++) {
            int team = ALL[i % 4];
            Tank tank = kit.spawned(i, team, false, new double[Stat.values().length]);
            ModeRules.Base base = TEAMS.base(team);

            assertThat(tank.x - tank.radius).isGreaterThanOrEqualTo(base.getMinX());
            assertThat(tank.x + tank.radius).isLessThanOrEqualTo(base.getMaxX());
            assertThat(tank.z - tank.radius).isGreaterThanOrEqualTo(base.getMinZ());
            assertThat(tank.z + tank.radius).isLessThanOrEqualTo(base.getMaxZ());
        }
    }

    @Test
    void shapesAndGemsStayOutOfTheFourBases() {
        SimKit kit = new SimKit(7, RULES);
        Shapes shapes = kit.world.shapes;
        Gems gems = kit.world.gems;
        double gemHalf = kit.world.battle.getGem().getSize() / 2;
        assertThat(shapes.count()).isEqualTo(550);
        assertThat(gems.count()).isEqualTo(17);
        for (ModeRules.Base base : TEAMS.getBases()) {
            for (int s = 0; s < shapes.count(); s++) {
                assertThat(touches(base, shapes.x[s], shapes.z[s], shapes.halfSize(s))).as("shape %d", s).isFalse();
            }
            for (int g = 0; g < gems.count(); g++) {
                assertThat(touches(base, gems.x[g], gems.z[g], gemHalf)).as("gem %d", g).isFalse();
            }
        }
    }

    private static boolean touches(ModeRules.Base base, double x, double z, double half) {
        return x + half >= base.getMinX() && x - half <= base.getMaxX() && z + half >= base.getMinZ() && z - half <= base.getMaxZ();
    }

    private static SimKit emptyMap() {
        return new SimKit(1, SimKit.teamsWithThings(Mode.TEAMS4, 0, 0));
    }

    /** The base of the team touches the corner (sx, sz) of the map: −1 for the low side, 1 for the high one. */
    private static void assertCorner(int team, int sx, int sz) {
        ModeRules.Base base = TEAMS.base(team);
        double half = RULES.getMapHalfSize();
        assertThat(sx < 0 ? base.getMinX() : base.getMaxX()).as("team %d x", team).isEqualTo(sx * half);
        assertThat(sz < 0 ? base.getMinZ() : base.getMaxZ()).as("team %d z", team).isEqualTo(sz * half);
        assertThat(base.getMaxX() - base.getMinX()).isEqualTo(60);
        assertThat(base.getMaxZ() - base.getMinZ()).isEqualTo(60);
    }
}
