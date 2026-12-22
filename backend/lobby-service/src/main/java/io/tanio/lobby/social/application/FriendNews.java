package io.tanio.lobby.social.application;

import lombok.Value;

/**
 * What changed between players (lobby.md §8). FriendService publishes these Spring events inside its transaction; the module live
 * receives them after the commit and pushes them over the sockets of both sides. So this module doesn't know sockets.
 */
public final class FriendNews {

    private FriendNews() {
    }

    @Value
    public static class RequestSent {
        FriendRequestInfo request;
        long to;
    }

    /** Accepted, declined, cancelled, removed by a block or by the deletion of an account. */
    @Value
    public static class RequestGone {
        long requestId;
        long from;
        long to;
    }

    @Value
    public static class FriendsMade {
        long a;
        long b;
    }

    /** Removed by one of them, by a block, by an admin or by the deletion of an account. */
    @Value
    public static class FriendsParted {
        long a;
        long b;
    }

    /** One blocked the other (lobby.md §8). The friendship's end comes as FriendsParted; step 3b uses this for the party. */
    @Value
    public static class Blocked {
        long by;
        long blocked;
    }
}
