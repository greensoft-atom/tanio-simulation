package io.tanio.player.profile.domain;

import io.tanio.common.data.AssignedIdEntity;
import io.tanio.common.events.AccountStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * The main row of a player. Every transaction that changes something of a player locks this row first
 * (docs/backend/database.md, section 5).
 */
@Entity
@Table(name = "player")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Player extends AssignedIdEntity<Long> {

    @Id
    private Long accountId;
    private String nickname;
    private Integer tag;
    private Instant nicknameChangedAt;
    /** A copy: identity-service decides it. */
    @Enumerated(EnumType.STRING)
    private AccountStatus status;
    private Instant statusChangedAt;
    private Integer level;
    /** Exp inside the current level. */
    private Long exp;
    private Long totalExp;
    private Long vipPoints;
    private Integer vipLevel;
    private Integer birthMonth;
    private Integer birthDay;
    /** From lobby (GuildMembershipChanged, D173): shown on the profile card and, through ProfileChanged, on the boards. */
    private Long guildId;
    /** Lobby's count of the joins and leaves of this account: an older GuildMembershipChanged is ignored. */
    private Long guildVersion;
    private Long profileVersion;
    private Instant createdAt;
    private Instant updatedAt;

    public static Player create(Long accountId, String nickname, int tag, Instant now) {
        Player player = new Player();
        player.accountId = accountId;
        player.nickname = nickname;
        player.tag = tag;
        player.status = AccountStatus.ACTIVE;
        player.level = 1;
        player.exp = 0L;
        player.totalExp = 0L;
        player.vipPoints = 0L;
        player.vipLevel = 0;
        player.guildVersion = 0L;
        player.profileVersion = 1L;
        player.createdAt = now;
        player.updatedAt = now;
        return player;
    }

    /** Always 4 digits. The client shows nickname#tag. */
    public String tagText() {
        return String.format("%04d", tag);
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public boolean isDeleted() {
        return status == AccountStatus.DELETED;
    }

    /** @return when the nickname can be changed again, or empty if it can be changed now */
    public Optional<Instant> nextNicknameChange(Duration waitingTime, Instant now) {
        return Optional.ofNullable(nicknameChangedAt).map(changed -> changed.plus(waitingTime)).filter(now::isBefore);
    }

    /** The player chose a new name. The waiting time for the next change starts now. */
    public void rename(String newNickname, int newTag, Instant now) {
        nickname = newNickname;
        tag = newTag;
        nicknameChangedAt = now;
        profileVersion++;
        updatedAt = now;
    }

    /** An admin replaced a bad name. The player can choose a new one at once. */
    public void resetNickname(String newNickname, int newTag, Instant now) {
        nickname = newNickname;
        tag = newTag;
        nicknameChangedAt = null;
        profileVersion++;
        updatedAt = now;
    }

    public boolean hasBirthday() {
        return birthMonth != null;
    }

    /** Only once (D59). The date is checked before. */
    public void setBirthday(int month, int day, Instant now) {
        if (hasBirthday()) {
            throw new IllegalStateException("Player " + accountId + " has a birthday already");
        }
        birthMonth = month;
        birthDay = day;
        updatedAt = now;
    }

    /**
     * Copies the status from identity-service. A deleted account is final (D107): the name and the birthday are removed.
     * The row stays, because the history of gems and purchases points to it.
     *
     * @param changedAt the time of the change there
     * @return false if a newer change is already known, or the account is deleted; then nothing happens
     */
    public boolean changeStatus(AccountStatus newStatus, Instant changedAt, Instant now) {
        if (isDeleted() || statusChangedAt != null && changedAt.isBefore(statusChangedAt)) {
            return false;
        }
        if (newStatus != status) {
            profileVersion++; // the boards hide a banned or deleted player and show it again after an unban (D133)
        }
        status = newStatus;
        statusChangedAt = changedAt;
        updatedAt = now;
        if (newStatus == AccountStatus.DELETED) {
            nickname = "~" + accountId;
            birthMonth = null;
            birthDay = null;
        }
        return true;
    }

    /** @param levelForPoints the VIP level for the new number of points. A level that was reached once is never lost */
    public void addVipPoints(long points, int levelForPoints, Instant now) {
        vipPoints += points;
        updatedAt = now;
        if (levelForPoints > vipLevel) {
            vipLevel = levelForPoints;
            profileVersion++; // others see the VIP badge
        }
    }

    /**
     * @param added    counts for the board of all exp ever earned
     * @param newLevel the level after it, never lower than now
     * @param newExp   the exp inside the new level
     */
    public void addExp(long added, int newLevel, long newExp, Instant now) {
        totalExp += added;
        exp = newExp;
        updatedAt = now;
        if (newLevel > level) {
            level = newLevel;
            profileVersion++; // others see the level
        }
    }

    /**
     * The guild from lobby (D173), also for a banned player: its copy is right again after an unban. Every change that is taken
     * raises the profile version, so the boards get the guild: also the same version again (an admin sends all cards), which
     * repairs the copy in ranking too.
     *
     * @param version lobby's count of the joins and leaves of this account
     * @return false if a newer change is known already; then nothing changes
     */
    public boolean changeGuild(Long newGuildId, long version, Instant now) {
        if (version < guildVersion) {
            return false;
        }
        guildVersion = version;
        guildId = newGuildId;
        profileVersion++;
        updatedAt = now;
        return true;
    }

    /** Another avatar, cannon shape or skin: others see it. */
    public void changeLook(Instant now) {
        profileVersion++;
        updatedAt = now;
    }

    @Override
    public Long getId() {
        return accountId;
    }
}
