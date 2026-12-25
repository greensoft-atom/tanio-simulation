package io.tanio.lobby.game.application;

import java.time.Duration;
import java.time.Instant;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The rooms kept free for tournament games (guild-battles.md §5.3, D188). The contest engine says in each run (every 30 s) how many
 * rooms the tournaments need in the next minutes; the room choice of everything else keeps that many free on the nodes that play
 * Guild War. A count ends {@link #KEEP} after it was given, so a stopped engine holds nothing back for long (the engine runs every
 * 30 s, tanio.lobby.contests-every, which must stay well below it). Memory only: the lobby runs as one instance, and after its
 * restart nothing is held until the engine's first run.
 */
@Slf4j
@Component
public class RoomReserve {

    /** A count holds this long; the engine gives a new one every 30 s. */
    public static final Duration KEEP = Duration.ofMinutes(2);

    private int rooms;
    private Instant until = Instant.EPOCH;
    /** The last state that was logged, so the log shows each change once. */
    private boolean loggedHolding;

    /** The rooms held, and until when this count holds. */
    @Value
    public static class Hold {
        int rooms;
        Instant until;
    }

    /** The rooms the tournaments need now; 0 ends the hold. */
    public synchronized void hold(int rooms, Instant now) {
        if (rooms < 0) {
            throw new IllegalArgumentException("rooms: " + rooms);
        }
        if (rooms != rooms(now)) {
            log.info("Room reserve: {} room(s) for tournament games{}", rooms, rooms == 0 ? "" : ", until " + now.plus(KEEP));
        }
        this.rooms = rooms;
        this.until = rooms == 0 ? now : now.plus(KEEP);
    }

    /** The rooms to keep free now: 0 once the last count is older than {@link #KEEP}. */
    public synchronized int rooms(Instant now) {
        return now.isBefore(until) ? rooms : 0;
    }

    /** The count as it was given, also an old one, for the admin. */
    public synchronized Hold current() {
        return new Hold(rooms, until);
    }

    /** Logs once when other modes start and stop being held back from new rooms (called with the state of the reserve). */
    public synchronized void holding(boolean holding, int free, Instant now) {
        if (holding != loggedHolding) {
            loggedHolding = holding;
            if (holding) {
                log.info("Room reserve: {} free room(s) for {} held: other modes open no new room on Guild War nodes", free, rooms(now));
            } else {
                log.info("Room reserve: other modes open rooms again ({} free, {} held)", free, rooms(now));
            }
        }
    }
}
