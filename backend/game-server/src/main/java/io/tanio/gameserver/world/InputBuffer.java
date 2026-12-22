package io.tanio.gameserver.world;

import io.tanio.game.protocol.ClientMessage;
import io.tanio.game.protocol.Protocol;

/**
 * The inputs of one player that wait for their tick (game-protocol.md §8.1): at most one is used per tick, the buffer keeps 4,
 * stays short, and an empty buffer repeats the last input for at most 3 ticks.
 */
public final class InputBuffer {

    public static final int CAPACITY = 4;
    /** 2 or more inputs for this many ticks in a row: the oldest is dropped. */
    static final int SHRINK_AFTER_TICKS = 20;
    /** An empty buffer repeats the last input this many ticks, then the tank stands still. */
    static final int REPEAT_TICKS = 3;

    private final ClientMessage.Input[] inputs = new ClientMessage.Input[CAPACITY];
    private int first;
    private int size;
    private int ticksWithBacklog;
    private int ticksRepeated;
    private ClientMessage.Input last;
    /** The seq of the newest input used: Tick.ackSeq. */
    private int ackSeq = Protocol.NO_INPUT_YET;

    public void add(ClientMessage.Input input) {
        if (size == CAPACITY) {
            dropOldest();
        }
        inputs[(first + size) % CAPACITY] = input;
        size++;
    }

    /**
     * The input of this tick: the oldest one waiting, or the last one again (at most 3 ticks).
     *
     * @return null when the tank must stand still (nothing came, or nothing came for too long)
     */
    public ClientMessage.Input take() {
        if (size >= 2) {
            if (++ticksWithBacklog >= SHRINK_AFTER_TICKS) {
                dropOldest();
                ticksWithBacklog = 0;
            }
        } else {
            ticksWithBacklog = 0;
        }
        if (size > 0) {
            last = inputs[first];
            inputs[first] = null;
            first = (first + 1) % CAPACITY;
            size--;
            ticksRepeated = 0;
            ackSeq = last.getSeq();
            return last;
        }
        if (last != null && ticksRepeated < REPEAT_TICKS) {
            ticksRepeated++;
            return last;
        }
        return null;
    }

    public int ackSeq() {
        return ackSeq;
    }

    public int size() {
        return size;
    }

    /** A new connection (rule 4): nothing old is used, and ackSeq is 65,535 until the first input of the connection. */
    public void clear() {
        clearWaiting();
        ackSeq = Protocol.NO_INPUT_YET;
    }

    /** A new life (rule 4): the inputs of the death screen aren't used. ackSeq stays, the numbers of the connection go on. */
    public void clearWaiting() {
        for (int i = 0; i < CAPACITY; i++) {
            inputs[i] = null;
        }
        first = 0;
        size = 0;
        ticksWithBacklog = 0;
        ticksRepeated = 0;
        last = null;
    }

    private void dropOldest() {
        inputs[first] = null;
        first = (first + 1) % CAPACITY;
        size--;
    }
}
