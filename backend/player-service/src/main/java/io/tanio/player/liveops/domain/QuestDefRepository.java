package io.tanio.player.liveops.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestDefRepository extends JpaRepository<QuestDef, Long> {

    boolean existsByCode(String code);

    List<QuestDef> findAllByOrderByKindAscSortAscIdAsc();

    /** The pool of a daily draw, read at the draw, so a quest that was just switched off is never drawn. */
    List<QuestDef> findByKindAndEnabledTrueAndMinPlayerLevelLessThanEqualOrderBySortAscIdAsc(QuestKind kind, int level);
}
