package io.tanio.lobby.guild.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuildMatchPlayerRepository extends JpaRepository<GuildMatchPlayer, GuildMatchPlayer.Key> {

    List<GuildMatchPlayer> findByGuildMatchIdOrderByTeamAscAccountIdAsc(long guildMatchId);
}
