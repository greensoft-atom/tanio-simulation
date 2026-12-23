package io.tanio.player.liveops.domain;

/** DAILY: a new set every game day. OVERALL: once per account, can be chained (liveops.md §2.1). */
public enum QuestKind {
    DAILY,
    OVERALL
}
