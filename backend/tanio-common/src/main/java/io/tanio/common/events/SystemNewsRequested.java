package io.tanio.common.events;

import java.time.Instant;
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
}
