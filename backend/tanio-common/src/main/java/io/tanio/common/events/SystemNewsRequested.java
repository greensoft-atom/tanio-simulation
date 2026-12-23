package io.tanio.common.events;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.Value;

/**
 * A service → player: a news post of the system (liveops.md §4, D181), for example the end of a contest. The sender writes it in the
 * transaction of the change it tells about; player-service publishes it once per {@code sourceKey}, and one whose expireAt has passed
 * not at all. The aggregate is minus the id of what it tells about (contest 12: -12), as the outbox holds back by the aggregate alone
 * and accounts and guilds have the positive ids: a post that can't be shown holds back only the later posts of its contest.
 */
@Value
public class SystemNewsRequested {
    /** Unique for the post, at most 60 characters, like "contest-12-end": the same key again changes nothing. */
    String sourceKey;
    /** NOTICE, EVENT, UPDATE or MAINTENANCE. */
    String category;
    /** Per language ("en", "ko"); English is needed. */
    Map<String, String> title;
    Map<String, String> body;
    boolean pinned;
    /** Empty: when it arrives. */
    Instant publishAt;
    /** Empty: never. */
    Instant expireAt;
    /**
     * The keys of earlier posts that end when this one arrives (their expireAt becomes now), like contest-12-open with the cancel of
     * contest 12; also when this post exists already. Empty or null (older events): none.
     */
    List<String> ends;
}
