package io.tanio.player.liveops.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.GameDay;
import io.tanio.common.data.Json;
import io.tanio.common.error.ApiException;
import io.tanio.common.gamedata.Reward;
import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.player.liveops.domain.PlayerQuest;
import io.tanio.player.liveops.domain.PlayerQuestRepository;
import io.tanio.player.liveops.domain.QuestDef;
import io.tanio.player.liveops.domain.QuestDefRepository;
import io.tanio.player.liveops.domain.QuestKind;
import io.tanio.player.liveops.domain.QuestObjective;
import io.tanio.player.liveops.domain.Texts;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.progression.application.ProgressionService;
import io.tanio.player.shop.application.RewardService;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The quests that admins write (liveops.md §2.1, D160). Never deleted, only switched off. Kind, objective, mode, target, reward and
 * predecessor are fixed once a quest exists; title, lowest level, weight, order and the switch can change.
 */
@Service
@RequiredArgsConstructor
public class QuestDefService {

    static final int TITLE_LENGTH = 60;

    private final QuestDefRepository repository;
    private final QuestDefs defs;
    private final PlayerQuestRepository rows;
    private final ProfileService profiles;
    private final RewardService rewards;
    private final ProgressionService progression;
    private final GameData gameData;
    private final GameDay gameDay;
    private final Json json;
    private final Clock clock;

    /** Every quest, also switched-off ones: daily first, then in the order of the lists. Read from the database, not from memory. */
    public List<QuestInfo> all() {
        return repository.findAllByOrderByKindAscSortAscIdAsc().stream().map(def -> QuestInfo.of(Quest.of(def, json)))
                .collect(Collectors.toList());
    }

    public QuestInfo get(Long id) {
        return QuestInfo.of(Quest.of(find(id), json));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public QuestInfo create(QuestChange wanted) {
        if (wanted.getObjective() != null && wanted.getObjective().counts() == QuestObjective.Counts.NOT_YET) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "QUEST_OBJECTIVE_NOT_READY", "objective: no results count for "
                    + wanted.getObjective() + " yet. It comes with the matches of a later step");
        }
        String modeName = mode(wanted);
        if (modeName != null) {
            Mode mode = Mode.ofName(modeName);
            if (mode == null || !gameData.modes().contains(mode)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "QUEST_MODE_NOT_READY", "mode: the game-server has only the modes "
                        + new TreeSet<>(gameData.modes()) + ". Leave it empty for every mode");
            }
        }
        if (wanted.getCode() != null && repository.existsByCode(wanted.getCode())) {
            throw codeTaken(wanted.getCode());
        }
        QuestDef def;
        try {
            Reward reward = read(wanted.getReward());
            rewards.checkGift(reward);
            checkTarget(wanted.getObjective(), modeName, wanted.getTarget());
            def = QuestDef.of(wanted.getCode(), wanted.getKind(), wanted.getObjective(), modeName, wanted.getTarget(), reward,
                    wanted.getPrevQuestId(), json);
            checkPrevious(wanted.getPrevQuestId());
        } catch (IllegalArgumentException e) {
            throw invalid(e.getMessage());
        }
        try {
            return save(def, wanted);
        } catch (DataIntegrityViolationException e) {
            throw codeTaken(wanted.getCode()); // two admins at the same moment
        }
    }

    /** Always the complete quest, as GET gives it: the fixed part must be the same. */
    @Transactional(propagation = Propagation.MANDATORY)
    public QuestInfo change(Long id, QuestChange wanted) {
        QuestDef def = find(id);
        List<String> changed = new ArrayList<>();
        check(changed, "code", def.getCode(), wanted.getCode());
        check(changed, "kind", def.getKind(), wanted.getKind());
        check(changed, "objective", def.getObjective(), wanted.getObjective());
        check(changed, "mode", def.getModeFilter(), mode(wanted));
        check(changed, "target", def.getTarget(), wanted.getTarget());
        check(changed, "prevQuestId", def.getPrevQuestId(), wanted.getPrevQuestId());
        JsonNode reward;
        try {
            reward = read(wanted.getReward()).toJson();
        } catch (IllegalArgumentException e) {
            throw invalid(e.getMessage());
        }
        check(changed, "reward", Reward.read(json.tree(def.getReward())).toJson(), reward);
        if (!changed.isEmpty()) {
            throw invalid(String.join(", ", changed) + ": can't change once a quest exists, because players have started it."
                    + " Make a new quest and switch this one off");
        }
        return save(def, wanted);
    }

    /** After the transaction of a change: this instance sees it at once, the others within a minute. */
    public void readAgain() {
        defs.readAgain();
    }

    /**
     * A player's quests of a game day and every overall quest it has started, also claimed and switched-off ones.
     *
     * @param wantedDay null = today
     */
    public QuestsInfo ofPlayer(Long accountId, LocalDate wantedDay) {
        profiles.get(accountId); // an unknown player is a 404, not an empty list
        LocalDate day = wantedDay != null ? wantedDay : gameDay.of(clock.instant());
        Map<String, Map<Long, PlayerQuest>> byPeriod = rows.findByAccountIdAndPeriodKeyIn(accountId,
                Arrays.asList(day.toString(), PlayerQuest.OVERALL)).stream()
                .collect(Collectors.groupingBy(PlayerQuest::getPeriodKey, Collectors.toMap(PlayerQuest::getQuestId, row -> row)));
        return new QuestsInfo(day, gameDay.start(day.plusDays(1)), views(byPeriod.get(day.toString())),
                views(byPeriod.get(PlayerQuest.OVERALL)));
    }

    /** The quest's own reward: the VIP bonus of a daily quest is added at the claim, with the VIP level of that moment. */
    private List<QuestView> views(Map<Long, PlayerQuest> byQuest) {
        if (byQuest == null) {
            return new ArrayList<>();
        }
        return defs.of(byQuest.keySet()).stream().map(quest -> QuestView.of(quest, byQuest.get(quest.id()), Texts.ENGLISH, quest.getReward()))
                .collect(Collectors.toList());
    }

    private QuestInfo save(QuestDef def, QuestChange wanted) {
        try {
            if (wanted.getMinPlayerLevel() > progression.maxLevel()) {
                throw new IllegalArgumentException("minPlayerLevel: the highest player level is " + progression.maxLevel());
            }
            Map<String, String> title = Texts.check("title", wanted.getTitle(), TITLE_LENGTH);
            def.change(title, wanted.getMinPlayerLevel(), wanted.getWeight(), wanted.getSort(), wanted.isEnabled(), json);
        } catch (IllegalArgumentException e) {
            throw invalid(e.getMessage());
        }
        return QuestInfo.of(Quest.of(repository.save(def), json));
    }

    /** A target that no player can reach would be a quest that can't be done. */
    private void checkTarget(QuestObjective objective, String mode, long target) {
        if (objective != null && objective.ofMatches() && mode != null && !Mode.ofName(mode).isMatch()) {
            throw new IllegalArgumentException("mode: " + objective + " counts only in match modes like DOMINATION; empty = all of them");
        }
        if (objective == QuestObjective.REACH_BATTLE_LEVEL && mode != null && Mode.ofName(mode).isClosed()) {
            throw new IllegalArgumentException("mode: " + mode + " starts every life at a high level; " + objective + " counts only"
                    + " in the other modes");
        }
        if (objective == QuestObjective.REACH_BATTLE_LEVEL && target > gameData.getBattle().getLevels().getMax()) {
            throw new IllegalArgumentException("target: the highest battle level is " + gameData.getBattle().getLevels().getMax());
        }
        if (objective == QuestObjective.REACH_PLAYER_LEVEL && target > progression.maxLevel()) {
            throw new IllegalArgumentException("target: the highest player level is " + progression.maxLevel());
        }
    }

    /** A successor of a switched-off quest would never open. */
    private void checkPrevious(Long prevQuestId) {
        if (prevQuestId != null && repository.findById(prevQuestId)
                .map(prev -> prev.getKind() != QuestKind.OVERALL || !prev.getEnabled()).orElse(true)) {
            throw new IllegalArgumentException("prevQuestId: there's no switched-on overall quest " + prevQuestId);
        }
    }

    /** Empty = every mode. */
    private static String mode(QuestChange wanted) {
        return wanted.getMode() == null || wanted.getMode().trim().isEmpty() ? null : wanted.getMode().trim();
    }

    private static void check(List<String> changed, String field, Object old, Object wanted) {
        if (!Objects.equals(old, wanted)) {
            changed.add(field);
        }
    }

    private static Reward read(JsonNode reward) {
        if (reward == null) {
            throw new IllegalArgumentException("reward is needed");
        }
        try {
            return Reward.read(reward);
        } catch (IllegalStateException e) {
            throw new IllegalArgumentException("reward: " + e.getMessage());
        }
    }

    private QuestDef find(Long id) {
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "QUEST_NOT_FOUND", "There's no quest with this id"));
    }

    private static ApiException codeTaken(String code) {
        return new ApiException(HttpStatus.CONFLICT, "QUEST_CODE_TAKEN", "Another quest has the code " + code);
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "QUEST_INVALID", message);
    }

    /** What an admin sends: the complete quest. */
    @lombok.Value
    public static class QuestChange {
        String code;
        QuestKind kind;
        Map<String, String> title;
        QuestObjective objective;
        String mode;
        long target;
        JsonNode reward;
        Long prevQuestId;
        int minPlayerLevel;
        int weight;
        int sort;
        boolean enabled;
    }
}
