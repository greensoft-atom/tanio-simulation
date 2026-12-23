package io.tanio.gameserver.net;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.protocol.MessageType;
import org.junit.jupiter.api.Test;

/** The limits of game-protocol.md §10. */
class RateLimitsTest {

    private final RateLimits limits = new RateLimits();

    @Test
    void inputsAbove30PerSecondAreDropped() {
        int taken = 0;
        for (int i = 0; i < 35; i++) {
            if (limits.check(MessageType.INPUT, 1000 + i * 20) == RateLimits.Verdict.TAKE) {
                taken++;
            }
        }
        assertThat(taken).isEqualTo(30);
        assertThat(limits.check(MessageType.INPUT, 2001)).as("a new second").isEqualTo(RateLimits.Verdict.TAKE);
    }

    @Test
    void aFloodOfInputForFiveSecondsEndsTheConnection() {
        RateLimits.Verdict last = null;
        long now = 5000;
        for (int second = 0; second < 5 && last != RateLimits.Verdict.FLOOD; second++) {
            for (int i = 0; i < 50 && last != RateLimits.Verdict.FLOOD; i++) {
                last = limits.check(MessageType.INPUT, now + second * 1000 + i * 19);
            }
            if (second < 4) {
                assertThat(last).as("second %s", second).isEqualTo(RateLimits.Verdict.DROP);
            }
        }
        assertThat(last).isEqualTo(RateLimits.Verdict.FLOOD);
    }

    @Test
    void aShortBurstIsOnlyDropped() {
        for (int i = 0; i < 100; i++) {
            assertThat(limits.check(MessageType.INPUT, 1000 + i * 5)).isNotEqualTo(RateLimits.Verdict.FLOOD);
        }
        for (int i = 0; i < 20; i++) {
            assertThat(limits.check(MessageType.INPUT, 3000 + i * 50)).isEqualTo(RateLimits.Verdict.TAKE);
        }
    }

    @Test
    void commandsPingsAndResyncHaveTheirOwnLimits() {
        assertThat(limits.check(MessageType.PING, 1000)).isEqualTo(RateLimits.Verdict.TAKE);
        assertThat(limits.check(MessageType.PING, 1001)).isEqualTo(RateLimits.Verdict.TAKE);
        assertThat(limits.check(MessageType.PING, 1002)).isEqualTo(RateLimits.Verdict.DROP);

        assertThat(limits.check(MessageType.RESYNC, 1003)).isEqualTo(RateLimits.Verdict.TAKE);
        assertThat(limits.check(MessageType.RESYNC, 2500)).as("one per 5 s").isEqualTo(RateLimits.Verdict.DROP);
        assertThat(limits.check(MessageType.RESYNC, 6100)).isEqualTo(RateLimits.Verdict.TAKE);

        int taken = 0;
        for (int i = 0; i < 15; i++) {
            if (limits.check(MessageType.ADD_STAT, 8000 + i) == RateLimits.Verdict.TAKE) {
                taken++;
            }
        }
        assertThat(taken).isEqualTo(10);
        assertThat(limits.check(MessageType.LEAVE, 8100)).as("Leave always counts").isEqualTo(RateLimits.Verdict.TAKE);
    }

    @Test
    void quickChatAndEmotesTogetherAre5Per5Seconds() {
        int taken = 0;
        for (int i = 0; i < 8; i++) {
            if (limits.check(i % 2 == 0 ? MessageType.QUICK_CHAT : MessageType.EMOTE, 1000 + i * 300) == RateLimits.Verdict.TAKE) {
                taken++;
            }
        }
        assertThat(taken).isEqualTo(5);
        assertThat(limits.check(MessageType.QUICK_CHAT, 5999)).as("the first one is 5 s old only at 6000")
                .isEqualTo(RateLimits.Verdict.DROP);
        assertThat(limits.check(MessageType.QUICK_CHAT, 6000)).isEqualTo(RateLimits.Verdict.TAKE);
        assertThat(limits.check(MessageType.EMOTE, 6001)).as("the second one was at 1300").isEqualTo(RateLimits.Verdict.DROP);
        assertThat(limits.check(MessageType.EMOTE, 6300)).isEqualTo(RateLimits.Verdict.TAKE);
    }

    @Test
    void aGuildCommandEveryThreeSeconds() {
        assertThat(limits.check(MessageType.GUILD_COMMAND, 1000)).isEqualTo(RateLimits.Verdict.TAKE);
        assertThat(limits.check(MessageType.GUILD_COMMAND, 3999)).isEqualTo(RateLimits.Verdict.DROP);
        assertThat(limits.check(MessageType.QUICK_CHAT, 3999)).as("its own limit").isEqualTo(RateLimits.Verdict.TAKE);
        assertThat(limits.check(MessageType.GUILD_COMMAND, 4000)).isEqualTo(RateLimits.Verdict.TAKE);
    }
}
