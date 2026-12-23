package io.tanio.player.liveops.domain;

/** A gift for many players (liveops.md §3). */
public enum CampaignKind {
    /** For example New Year: every player of the level while it runs. */
    HOLIDAY,
    /** After a problem: optionally only accounts that existed before a time. */
    COMPENSATION
}
