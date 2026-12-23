package io.tanio.player.liveops.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerQuestRepository extends JpaRepository<PlayerQuest, PlayerQuest.Key> {

    /** The rows of these periods: a game day and {@link PlayerQuest#OVERALL}. */
    List<PlayerQuest> findByAccountIdAndPeriodKeyIn(Long accountId, Collection<String> periodKeys);
}
