package io.tanio.lobby.social.application;

import java.time.Instant;
import java.util.List;
import lombok.Value;

/** Everything between one player and others, for admins (administration.md §4.5): also hidden cards, newest first. */
@Value
public class Relations {

    List<Relation> friends;
    List<Relation> requestsIn;
    List<Relation> requestsOut;
    List<Relation> blocks;
    /** How many players blocked this one: a sign for moderators, never shown to players. */
    long blockedBy;

    @Value
    public static class Relation {
        long accountId;
        /** Name#0042; empty while the card hasn't arrived. */
        String name;
        boolean hidden;
        Instant since;
        /** Requests only. */
        Long requestId;
    }
}
