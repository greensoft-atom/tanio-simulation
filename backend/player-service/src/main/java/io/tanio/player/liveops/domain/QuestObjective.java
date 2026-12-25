package io.tanio.player.liveops.domain;

/**
 * What a quest counts (liveops.md §2.1, D160). Most count the results of lives; REACH_PLAYER_LEVEL and LOGIN_DAYS are states of the
 * account, set when the quests are read or claimed. The two objectives of guild matches aren't counted yet (NOT_YET).
 */
public enum QuestObjective {

    /** Kills of players and bots. */
    KILL_PLAYERS(Counts.SUM),
    DESTROY_SHAPES(Counts.SUM),
    /** Progress in active seconds, the target in minutes. */
    PLAY_MINUTES(Counts.SUM),
    /** The exp that a life gained, not its score: the score includes the exp that a respawn keeps. */
    EARN_SCORE(Counts.SUM),
    /** Gems picked up, not their value. */
    COLLECT_GEMS(Counts.SUM),
    /** Every use of equipment. */
    USE_EQUIPMENT(Counts.SUM),
    /** The highest battle level of a life. */
    REACH_BATTLE_LEVEL(Counts.HIGHEST),
    REACH_PLAYER_LEVEL(Counts.STATE),
    LOGIN_DAYS(Counts.STATE),
    /** Matches of a match mode (Domination) that counted and that the player played long enough: qualified (D171). */
    PLAY_MATCHES(Counts.SUM),
    /** Qualified matches that the player's team won. */
    WIN_MATCHES(Counts.SUM),
    /** Not counted yet: Guild War (step 4g) was built without it, so the admin API refuses it. */
    PLAY_GUILD_MATCHES(Counts.NOT_YET),
    /** Not counted yet, like PLAY_GUILD_MATCHES. */
    GUILD_WINS(Counts.NOT_YET);

    /** How the progress grows. */
    public enum Counts {
        /** Each result adds to it. */
        SUM,
        /** The best result so far. */
        HIGHEST,
        /** A value of the account, only for overall quests. */
        STATE,
        /** No results feed it yet: the admin API refuses it. */
        NOT_YET
    }

    private final Counts counts;

    QuestObjective(Counts counts) {
        this.counts = counts;
    }

    public Counts counts() {
        return counts;
    }

    /** Only the final lives of matches feed it. */
    public boolean ofMatches() {
        return this == PLAY_MATCHES || this == WIN_MATCHES;
    }

    /** Results of lives feed it. */
    public boolean fromLives() {
        return counts == Counts.SUM || counts == Counts.HIGHEST;
    }

    /** The progress at which the quest is done: a target in minutes is counted in seconds. */
    public long goal(long target) {
        return this == PLAY_MINUTES ? target * 60 : target;
    }

    /** The progress in the unit of the target. */
    public long shown(long progress) {
        return this == PLAY_MINUTES ? progress / 60 : progress;
    }
}
