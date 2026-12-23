package io.tanio.ranking.boards.application;

import java.util.List;
import lombok.Value;

/** GET /leaderboards/{board} (ranking.md §5.4). */
@Value
public class BoardPage {
    String board;
    /** Empty for the level board. */
    String mode;
    String period;
    /** Empty if there is no such period now: the season before season.first-day. */
    String periodKey;
    List<Entry> entries;
    /** Empty if the caller has no entry, or is hidden. */
    Me me;

    @Value
    public static class Entry {
        int rank;
        long accountId;
        String nickname;
        int tag;
        /** Item code; empty = the standard look. */
        String avatar;
        int level;
        /** The tag of the player's guild (D173); empty = none. */
        String guildTag;
        long value;
    }

    @Value
    public static class Me {
        /** Empty above 10,000: the client shows "10,000+". */
        Integer rank;
        long value;
    }
}
