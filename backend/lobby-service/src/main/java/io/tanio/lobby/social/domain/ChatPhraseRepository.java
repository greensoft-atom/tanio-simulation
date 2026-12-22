package io.tanio.lobby.social.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatPhraseRepository extends JpaRepository<ChatPhrase, Integer> {

    List<ChatPhrase> findByEnabledTrueOrderBySortAscIdAsc();
}
