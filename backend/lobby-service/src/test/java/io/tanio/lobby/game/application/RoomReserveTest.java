package io.tanio.lobby.game.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** The room reserve for tournament games (D188): a count holds 2 min, and 0 ends it at once. */
class RoomReserveTest {

    private static final Instant T0 = Instant.parse("2026-12-25T18:00:00Z");

    @Test
    void aCountHoldsTwoMinutesAndZeroEndsIt() {
        RoomReserve reserve = new RoomReserve();
        assertThat(reserve.rooms(T0)).as("nothing before the engine's first count").isZero();
        reserve.hold(3, T0);
        assertThat(reserve.rooms(T0.plus(RoomReserve.KEEP).minusMillis(1))).isEqualTo(3);
        assertThat(reserve.rooms(T0.plus(RoomReserve.KEEP))).as("no new count: it ends").isZero();
        assertThat(reserve.current().getRooms()).as("the admin still sees the last count").isEqualTo(3);
        reserve.hold(2, T0.plusSeconds(30));
        assertThat(reserve.rooms(T0.plus(RoomReserve.KEEP))).as("a newer count").isEqualTo(2);
        reserve.hold(0, T0.plusSeconds(60));
        assertThat(reserve.rooms(T0.plusSeconds(60))).isZero();
        assertThatThrownBy(() -> reserve.hold(-1, T0)).isInstanceOf(IllegalArgumentException.class);
    }
}
