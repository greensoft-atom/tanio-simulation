package io.tanio.lobby.social.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuildCommandRepository extends JpaRepository<GuildCommand, Integer> {

    List<GuildCommand> findByEnabledTrueOrderBySortAscIdAsc();
}
