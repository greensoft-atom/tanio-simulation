package io.tanio.common.events;

import java.time.Instant;
import java.util.Map;
import lombok.Value;

/**
 * A service → player: a news post of the system (liveops.md §4, D181), for example the end of a contest. The sender writes it in the
 * transaction of the change it tells about; player-service publishes it once per {@code sourceKey}. The aggregate is the thing it
 * tells about (a contest id): a post that can't be shown holds back only the later posts of the same aggregate.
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
}
