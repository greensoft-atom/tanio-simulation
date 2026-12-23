package io.tanio.player.liveops.domain;

import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import java.util.Map;
import java.util.regex.Pattern;
import javax.persistence.Column;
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
 * A quest that admins write (liveops.md §2.1, D160). Kind, objective, mode, target, reward and predecessor are fixed once it exists:
 * player_quest keeps only the progress, so a change of them would change quests that players have already started or done. For such a
 * change an admin makes a new quest and switches this one off. Never deleted: rows of players point to it.
 */
@Entity
@Table(name = "quest_def")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuestDef {

    public static final int MAX_WEIGHT = 1_000;
    /** Far above any real target, and with minutes in seconds still far inside a long. */
    public static final long MAX_TARGET = 1_000_000_000;
    /** A daily quest of more minutes than a day has can't be done. */
    public static final long MINUTES_PER_DAY = 24 * 60;
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{2,39}");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    @Enumerated(EnumType.STRING)
    private QuestKind kind;
    /** JSON, text per language. */
    @Column(columnDefinition = "json")
    private String title;
    @Enumerated(EnumType.STRING)
    private QuestObjective objective;
    /** A mode name, null = every mode. */
    private String modeFilter;
    private Long target;
    /** JSON in the format of Reward. */
    @Column(columnDefinition = "json")
    private String reward;
    /** Only for overall quests: this one opens when that one is completed. */
    private Long prevQuestId;
    private Integer minPlayerLevel;
    /** The chance to be drawn into a daily set. */
    private Integer weight;
    private Integer sort;
    private Boolean enabled;

    /**
     * The fixed part; the rest comes with {@link #change}. The caller checks what needs other data: the mode, the reward's items, the
     * predecessor.
     *
     * @throws IllegalArgumentException with the reason for the admin
     */
    public static QuestDef of(String code, QuestKind kind, QuestObjective objective, String modeFilter, long target, Reward reward,
            Long prevQuestId, Json json) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("code: 3 to 40 of A-Z, 0-9 and _, beginning with a letter, for example D_KILL_10");
        }
        if (kind == null || objective == null) {
            throw new IllegalArgumentException("kind and objective are needed");
        }
        if (objective.counts() == QuestObjective.Counts.STATE && (kind != QuestKind.OVERALL || modeFilter != null)) {
            throw new IllegalArgumentException("objective: " + objective + " is only for overall quests, without a mode");
        }
        if (target < 1 || target > MAX_TARGET) {
            throw new IllegalArgumentException("target must be 1 to " + MAX_TARGET);
        }
        if (kind == QuestKind.DAILY && objective == QuestObjective.PLAY_MINUTES && target > MINUTES_PER_DAY) {
            throw new IllegalArgumentException("target: a daily quest can't take more than " + MINUTES_PER_DAY + " minutes");
        }
        if (prevQuestId != null && kind != QuestKind.OVERALL) {
            throw new IllegalArgumentException("prevQuestId: only overall quests are chained");
        }
        QuestDef quest = new QuestDef();
        quest.code = code;
        quest.kind = kind;
        quest.objective = objective;
        quest.modeFilter = modeFilter;
        quest.target = target;
        quest.reward = json.write(reward.toJson());
        quest.prevQuestId = prevQuestId;
        return quest;
    }

    /**
     * The part that can change.
     *
     * @throws IllegalArgumentException with the reason for the admin
     */
    public void change(Map<String, String> title, int minPlayerLevel, int weight, int sort, boolean enabled, Json json) {
        if (minPlayerLevel < 1) {
            throw new IllegalArgumentException("minPlayerLevel must be 1 or more");
        }
        if (weight < 1 || weight > MAX_WEIGHT) {
            throw new IllegalArgumentException("weight must be 1 to " + MAX_WEIGHT);
        }
        this.title = json.write(title);
        this.minPlayerLevel = minPlayerLevel;
        this.weight = weight;
        this.sort = sort;
        this.enabled = enabled;
    }

    public long goal() {
        return objective.goal(target);
    }

    /** A result of a life in this mode counts for it. */
    public boolean countsIn(String mode) {
        return objective.fromLives() && (modeFilter == null || modeFilter.equals(mode));
    }

    /** A player of this level may have it. */
    public boolean isFor(int level) {
        return level >= minPlayerLevel;
    }

    public boolean isDaily() {
        return kind == QuestKind.DAILY;
    }
}
