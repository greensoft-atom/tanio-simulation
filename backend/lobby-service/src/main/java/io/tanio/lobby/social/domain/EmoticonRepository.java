package io.tanio.lobby.social.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmoticonRepository extends JpaRepository<Emoticon, Integer> {

    List<Emoticon> findByEnabledTrueOrderBySortAscIdAsc();
}
