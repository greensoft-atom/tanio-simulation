package io.tanio.player.liveops.application;

import io.tanio.common.data.Cached;
import io.tanio.common.data.Json;
import io.tanio.player.liveops.domain.QuestDefRepository;
import io.tanio.player.liveops.domain.QuestKind;
import java.time.Clock;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Every quest definition, also switched-off ones, from memory (D160): read again after 60 seconds, and at once in the instance where
 * an admin changed one. The fixed part of a quest never changes, so an old copy only has an old title, order or switch. Lists of a
 * player's rows take each quest with {@link #get}, so a quest that this instance hasn't read yet is still shown; the daily draw reads
 * its pool from the database.
 */
@Component
class QuestDefs {

    private final QuestDefRepository repository;
    private final Json json;
    private final Cached<Map<Long, Quest>> all;

    QuestDefs(QuestDefRepository repository, Json json, Clock clock) {
        this.repository = repository;
        this.json = json;
        this.all = new Cached<>("quests", clock, () -> {
            Map<Long, Quest> byId = new LinkedHashMap<>();
            repository.findAllByOrderByKindAscSortAscIdAsc().forEach(def -> byId.put(def.getId(), Quest.of(def, json)));
            return byId;
        });
    }

    /** The order of the lists. */
    static final Comparator<Quest> ORDER = Comparator.comparing((Quest quest) -> quest.getDef().getSort()).thenComparing(Quest::id);

    /** In the order of the lists: kind, sort, id. */
    Collection<Quest> all() {
        return all.get().values();
    }

    /** @return null if there's no such quest. One that this instance hasn't read yet comes from the database. */
    Quest get(Long id) {
        Quest quest = all.get().get(id);
        return quest != null ? quest : repository.findById(id).map(def -> Quest.of(def, json)).orElse(null);
    }

    /** The quests of these ids, in the order of the lists; unknown ids are left out. */
    List<Quest> of(Collection<Long> ids) {
        return ids.stream().map(this::get).filter(Objects::nonNull).sorted(ORDER).collect(Collectors.toList());
    }

    /** The enabled daily quests up to this level, from the database. */
    List<Quest> dailyPool(int level) {
        return repository.findByKindAndEnabledTrueAndMinPlayerLevelLessThanEqualOrderBySortAscIdAsc(QuestKind.DAILY, level).stream()
                .map(def -> Quest.of(def, json)).collect(Collectors.toList());
    }

    void readAgain() {
        all.readAgain();
    }
}
