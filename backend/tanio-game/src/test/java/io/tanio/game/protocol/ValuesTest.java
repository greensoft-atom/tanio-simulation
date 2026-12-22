package io.tanio.game.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

/** The game values of game-protocol.md §3.3. */
class ValuesTest {

    @Test
    void positionsIn64thsOfAUnit() {
        assertThat(Values.pos(12.5)).isEqualTo(800);
        assertThat(Values.pos(-3.25)).isEqualTo(-208);
        assertThat(Values.pos(0.01)).isEqualTo(1);
        assertThat(Values.pos(199)).isEqualTo(12_736);
        assertThat(Values.posToUnits(800)).isEqualTo(12.5);
        assertThatThrownBy(() -> Values.pos(512)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aSmallMoveIsOneSignedByte() {
        assertThat(Values.fitsSmallMove(1000, 1127)).isTrue();
        assertThat(Values.fitsSmallMove(1000, 872)).isTrue();
        assertThat(Values.fitsSmallMove(1000, 1128)).isFalse();
        assertThat(Values.fitsSmallMove(1000, 871)).isFalse();
    }

    @Test
    void droneOffsetsAreQuartersAndStayInOneByte() {
        assertThat(Values.droneOffset(9)).isEqualTo(36);
        assertThat(Values.droneOffset(-4.5)).isEqualTo(-18);
        assertThat(Values.droneOffset(40)).isEqualTo(127);
        assertThat(Values.droneOffset(-40)).isEqualTo(-128);
        assertThat(Values.droneOffsetToUnits(36)).isEqualTo(9);
    }

    @Test
    void anglesTurnClockwiseFromUp() {
        assertThat(Values.ang16(0)).isZero();
        assertThat(Values.ang16(Math.PI / 2)).isEqualTo(16_384);
        assertThat(Values.ang16(-Math.PI / 2)).isEqualTo(49_152);
        assertThat(Values.ang16(2 * Math.PI)).isZero();
        assertThat(Values.ang16ToRadians(16_384)).isCloseTo(Math.PI / 2, within(1e-12));
        assertThat(Values.ang8(Math.PI)).isEqualTo(128);
        assertThat(Values.ang8(-Math.PI / 4)).isEqualTo(224);
        assertThat(Values.ang8ToRadians(64)).isCloseTo(Math.PI / 2, within(1e-12));
    }

    @Test
    void aLivingThingNeverShowsZeroHealth() {
        assertThat(Values.frac8(0)).isZero();
        assertThat(Values.frac8(-0.5)).isZero();
        assertThat(Values.frac8(Double.NaN)).isZero();
        assertThat(Values.frac8(0.0001)).isEqualTo(1);
        assertThat(Values.frac8(0.5)).isEqualTo(128);
        assertThat(Values.frac8(1)).isEqualTo(255);
        assertThat(Values.frac8(1.2)).isEqualTo(255);
    }

    @Test
    void speedsIn256thsOfAUnitPerSecond() {
        assertThat(Values.speed16(23)).isEqualTo(5888);
        assertThat(Values.speed16ToUnits(5888)).isEqualTo(23);
        assertThatThrownBy(() -> Values.speed16(256)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Values.speed16(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void numbersThatWrapAreComparedAcrossTheWrap() {
        assertThat(Values.serialDiff16(1, 65_535)).isEqualTo(2);
        assertThat(Values.serialDiff16(65_535, 1)).isEqualTo(-2);
        assertThat(Values.serialDiff16(300, 100)).isEqualTo(200);
    }
}
