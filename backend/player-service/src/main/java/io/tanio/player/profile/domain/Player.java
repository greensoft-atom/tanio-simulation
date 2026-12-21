package io.tanio.player.profile.domain;

import io.tanio.common.data.AssignedIdEntity;
import io.tanio.common.events.AccountStatus;
import java.time.Instant;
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
    private Long guildId;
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

    /**
     * Copies the status from identity-service.
     *
     * @param changedAt the time of the change there
     * @return false if a newer change is already known, then nothing happens
     */
    public boolean changeStatus(AccountStatus newStatus, Instant changedAt, Instant now) {
        if (statusChangedAt != null && changedAt.isBefore(statusChangedAt)) {
            return false;
        }
        status = newStatus;
        statusChangedAt = changedAt;
        updatedAt = now;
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
