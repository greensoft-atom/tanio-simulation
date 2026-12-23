package io.tanio.player.liveops.domain;

/** Where a reward box comes from (liveops.md §3). With the source ref it is unique per player, so nothing comes twice. */
public enum BoxSource {
    /** ref: the game day, 2026-12-23. */
    DAILY_LOGIN,
    /** ref: the year of the birthday. */
    BIRTHDAY,
    /** ref: the campaign id. */
    CAMPAIGN,
    /** ref: the contest id (Phase 5). */
    CONTEST,
    /** ref: the id of the row in the admin history. */
    ADMIN
}
