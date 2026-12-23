package io.tanio.player.liveops.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * The progress of one player in one quest (liveops.md §2.2). A daily quest has a row per game day, written with the whole set of the
 * day; an overall quest has one row, period "-", written with its first progress.
 */
@Entity
@Table(name = "player_quest")
@IdClass(PlayerQuest.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerQuest extends AssignedIdEntity<PlayerQuest.Key> {

    /** The period of overall quests. */
    public static final String OVERALL = "-";

    @Id
    private Long accountId;
    /** The game day of a daily quest, or {@link #OVERALL}. */
    @Id
    private String periodKey;
    @Id
    private Long questId;
    /** In the unit of the objective's goal: seconds for minutes. Never above the goal. */
    private Long progress;
    private Instant completedAt;
    private Instant claimedAt;

    public static PlayerQuest daily(Long accountId, LocalDate day, Long questId) {
        return start(accountId, day.toString(), questId);
    }

    public static PlayerQuest overall(Long accountId, Long questId) {
        return start(accountId, OVERALL, questId);
    }

    private static PlayerQuest start(Long accountId, String periodKey, Long questId) {
        PlayerQuest row = new PlayerQuest();
        row.accountId = accountId;
        row.periodKey = periodKey;
        row.questId = questId;
        row.progress = 0L;
        return row;
    }

    /** Adds to the progress. @return true if it changed */
    public boolean add(long amount, long goal, Instant now) {
        return amount > 0 && reach(progress + amount, goal, now);
    }

    /** Raises the progress to this value, never lowers it. @return true if it changed */
    public boolean reach(long value, long goal, Instant now) {
        long capped = Math.min(value, goal);
        if (isCompleted() || capped <= progress) {
            return false;
        }
        progress = capped;
        if (progress >= goal) {
            completedAt = now;
        }
        return true;
    }

    public boolean isCompleted() {
        return completedAt != null;
    }

    public boolean isClaimed() {
        return claimedAt != null;
    }

    /** The caller has checked that it is completed and not claimed. */
    public void claim(Instant now) {
        claimedAt = now;
    }

    /** The reference of the reward in the ledger: quest and period, so a daily quest pays once per day. */
    public String ref() {
        return questId + ":" + periodKey;
    }

    @Override
    public Key getId() {
        return new Key(accountId, periodKey, questId);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long accountId;
        private String periodKey;
        private Long questId;
    }
}
