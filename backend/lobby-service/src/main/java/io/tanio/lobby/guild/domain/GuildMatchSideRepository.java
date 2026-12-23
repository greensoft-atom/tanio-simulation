package io.tanio.lobby.guild.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuildMatchSideRepository extends JpaRepository<GuildMatchSide, GuildMatchSide.Key> {

    List<GuildMatchSide> findByGuildMatchIdOrderByTeam(long guildMatchId);

    List<GuildMatchSide> findByGuildMatchIdInOrderByGuildMatchIdAscTeamAsc(Collection<Long> guildMatchIds);
}
