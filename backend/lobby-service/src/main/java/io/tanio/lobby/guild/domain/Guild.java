package io.tanio.lobby.guild.domain;

import java.time.Instant;
import java.util.function.IntToLongFunction;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A guild (guild.md). Every transaction that changes something of a guild locks this row first (database.md §5). The row stays after
 * disbanding, with the name ~id and without a tag, so name and tag are free again.
 */
@Entity
@Table(name = "guild")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Guild {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    /** Null after disbanding. */
    private String tag;
    @Enumerated(EnumType.STRING)
    private GuildStatus status;
    @Enumerated(EnumType.STRING)
    private JoinPolicy joinPolicy;
    private int minLevelToJoin;
    private long leaderId;
    private int level;
    /** Inside the current level. */
    private long exp;
    /** Blue gems of the treasury (guild.md §3); never below 0 (CHECK). Every change has a row in guild_treasury_tx. */
    private long treasuryBlue;
    private int memberCount;
    /** +1 for every change of name, tag or level. */
    private long version;
    private Instant createdAt;
    private Instant disbandedAt;
    /** Checked in to this tournament (D186): no queue, no challenge until {@link #tournamentUntil} or until it is out. */
    private Long tournamentId;
    private Instant tournamentUntil;

    /** Step 1 of database.md §5: name and tag are reserved, the fee isn't paid yet. */
    public static Guild creating(String name, String tag, JoinPolicy policy, long leaderId, Instant now) {
        Guild g = new Guild();
        g.name = name;
        g.tag = tag;
        g.status = GuildStatus.CREATING;
        g.joinPolicy = policy;
        g.minLevelToJoin = 1;
        g.leaderId = leaderId;
        g.level = 1;
        g.memberCount = 1;
        g.version = 1;
        g.createdAt = now;
        return g;
    }

    public boolean isActive() {
        return status == GuildStatus.ACTIVE;
    }

    /** The tournament it checked in to, if it plays in it now. */
    public Long tournamentAt(Instant now) {
        return tournamentId != null && tournamentUntil != null && tournamentUntil.isAfter(now) ? tournamentId : null;
    }

    public boolean isCreating() {
        return status == GuildStatus.CREATING;
    }

    /** Step 3 of database.md §5: the fee is paid. */
    public void activate() {
        status = GuildStatus.ACTIVE;
    }

    public void settings(JoinPolicy policy, int minLevel) {
        joinPolicy = policy;
        minLevelToJoin = minLevel;
    }

    public void memberJoined() {
        memberCount++;
    }

    public void memberLeft() {
        memberCount--;
    }

    /** @param delta + income, − payout; the caller checks that it doesn't go below 0 */
    public void changeTreasury(long delta) {
        if (treasuryBlue + delta < 0) {
            throw new IllegalStateException("guild " + id + ": the treasury would go below 0");
        }
        treasuryBlue += delta;
    }

    public void newLeader(long accountId) {
        leaderId = accountId;
    }

    public void rename(String newName, String newTag) {
        name = newName;
        tag = newTag;
        version++;
    }

    /**
     * Adds exp and goes up while the exp reaches the next level (guild.md §2). At the highest level the exp still counts.
     *
     * @param expToNext the exp from a level to the next one; 0 if there is no next level
     * @return true if the level changed
     */
    public boolean addExp(long gained, IntToLongFunction expToNext) {
        exp += gained;
        boolean up = false;
        long need = expToNext.applyAsLong(level);
        while (need > 0 && exp >= need) {
            exp -= need;
            level++;
            up = true;
            need = expToNext.applyAsLong(level);
        }
        if (up) {
            version++;
        }
        return up;
    }

    /** Name ~id and no tag: both are free again. */
    public void disband(Instant now) {
        status = GuildStatus.DISBANDED;
        name = "~" + id;
        tag = null;
        memberCount = 0;
        disbandedAt = now;
        version++;
    }
}
