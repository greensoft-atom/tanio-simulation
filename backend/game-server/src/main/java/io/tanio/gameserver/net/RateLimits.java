package io.tanio.gameserver.net;

import io.tanio.game.protocol.MessageType;
import java.util.Arrays;

/**
 * The limits per connection of game-protocol.md §10, counted in windows of one second. Extra messages are dropped; only a flood of
 * Input (more than 40 per second for 5 seconds) ends the connection. Used by one I/O thread only.
 */
final class RateLimits {

    static final int INPUTS_PER_SECOND = 30;
    static final int FLOOD_INPUTS_PER_SECOND = 40;
    static final int FLOOD_SECONDS = 5;
    static final int COMMANDS_PER_SECOND = 10;
    static final int PINGS_PER_SECOND = 2;
    static final long RESYNC_EVERY_MILLIS = 5000;
    /** Quick chat and emotes together: at most this many within CHAT_WINDOW_MILLIS (as in the lobby, lobby.md §9). */
    static final int CHATS_PER_WINDOW = 5;
    static final long CHAT_WINDOW_MILLIS = 5000;
    /** A guild battle command at most this often (guild.md §4). */
    static final long GUILD_COMMAND_EVERY_MILLIS = 3000;

    enum Verdict { TAKE, DROP, FLOOD }

    private long windowStart = Long.MIN_VALUE / 4; // far in the past, without an overflow in "now - windowStart"
    private int inputs;
    private int commands;
    private int pings;
    private int floodSeconds;
    private long lastResync = Long.MIN_VALUE / 2;
    private long lastGuildCommand = Long.MIN_VALUE / 2;
    /** The times of the last chats, a ring: the oldest is at chatNext. */
    private final long[] chatTimes = new long[CHATS_PER_WINDOW];
    private int chatNext;

    RateLimits() {
        Arrays.fill(chatTimes, Long.MIN_VALUE / 2);
    }

    /** @param nowMillis a monotonic clock in ms */
    Verdict check(int type, long nowMillis) {
        roll(nowMillis);
        switch (type) {
            case MessageType.INPUT:
                inputs++;
                if (inputs > FLOOD_INPUTS_PER_SECOND && floodSeconds + 1 >= FLOOD_SECONDS) {
                    return Verdict.FLOOD;
                }
                return inputs <= INPUTS_PER_SECOND ? Verdict.TAKE : Verdict.DROP;
            case MessageType.PING:
                return ++pings <= PINGS_PER_SECOND ? Verdict.TAKE : Verdict.DROP;
            case MessageType.RESYNC:
                if (nowMillis - lastResync < RESYNC_EVERY_MILLIS) {
                    return Verdict.DROP;
                }
                if (++commands > COMMANDS_PER_SECOND) {
                    return Verdict.DROP;
                }
                lastResync = nowMillis;
                return Verdict.TAKE;
            case MessageType.LEAVE:
                return Verdict.TAKE;
            case MessageType.GUILD_COMMAND:
                if (nowMillis - lastGuildCommand < GUILD_COMMAND_EVERY_MILLIS || ++commands > COMMANDS_PER_SECOND) {
                    return Verdict.DROP;
                }
                lastGuildCommand = nowMillis;
                return Verdict.TAKE;
            case MessageType.QUICK_CHAT:
            case MessageType.EMOTE:
                if (nowMillis - chatTimes[chatNext] < CHAT_WINDOW_MILLIS || ++commands > COMMANDS_PER_SECOND) {
                    return Verdict.DROP;
                }
                chatTimes[chatNext] = nowMillis;
                chatNext = (chatNext + 1) % CHATS_PER_WINDOW;
                return Verdict.TAKE;
            default:
                return ++commands <= COMMANDS_PER_SECOND ? Verdict.TAKE : Verdict.DROP;
        }
    }

    private void roll(long nowMillis) {
        if (nowMillis - windowStart < 1000) {
            return;
        }
        boolean flooded = inputs > FLOOD_INPUTS_PER_SECOND;
        boolean nextSecond = nowMillis - windowStart < 2000;
        floodSeconds = flooded && nextSecond ? floodSeconds + 1 : 0;
        windowStart = nowMillis;
        inputs = 0;
        commands = 0;
        pings = 0;
    }
}
