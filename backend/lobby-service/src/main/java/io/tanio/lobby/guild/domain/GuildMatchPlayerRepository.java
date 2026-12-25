package io.tanio.lobby.guild.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildMatchPlayerRepository extends JpaRepository<GuildMatchPlayer, GuildMatchPlayer.Key> {

    List<GuildMatchPlayer> findByGuildMatchIdOrderByTeamAscAccountIdAsc(long guildMatchId);

    /** For the nightly purge (D192). */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM guild_match_player WHERE guild_match_id IN (:ids)")
    int deleteOfMatches(@Param("ids") Collection<Long> ids);
}
