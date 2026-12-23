package io.tanio.player.liveops.application;

import io.tanio.common.gamedata.Reward;
import io.tanio.player.liveops.domain.PlayerQuest;
import io.tanio.player.liveops.domain.QuestKind;
import io.tanio.player.liveops.domain.QuestObjective;
import io.tanio.player.liveops.domain.Texts;
import java.time.Instant;
import lombok.Value;

/** One quest of a player. target and progress are in the unit of the objective (minutes for PLAY_MINUTES). */
@Value
public class QuestView {
    Long questId;
    String code;
    QuestKind kind;
    String title;
    QuestObjective objective;
    /** null = every mode */
    String mode;
    long target;
    long progress;
    /** null = not yet */
    Instant completedAt;
    /** null = not yet */
    Instant claimedAt;
    /** What a claim gives now: for a daily quest with the VIP bonus on gems. */
    Reward reward;

    /** @param row null = no progress yet */
    static QuestView of(Quest quest, PlayerQuest row, String language, Reward reward) {
        QuestObjective objective = quest.getDef().getObjective();
        return new QuestView(quest.id(), quest.getDef().getCode(), quest.getDef().getKind(),
                Texts.in(quest.getTitle(), language), objective, quest.getDef().getModeFilter(),
                quest.getDef().getTarget(), row == null ? 0 : objective.shown(row.getProgress()), row == null ? null : row.getCompletedAt(),
                row == null ? null : row.getClaimedAt(), reward);
    }
}
