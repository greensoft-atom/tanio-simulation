package io.tanio.lobby.guild.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildMatchSideRepository extends JpaRepository<GuildMatchSide, GuildMatchSide.Key> {

    List<GuildMatchSide> findByGuildMatchIdOrderByTeam(long guildMatchId);

    List<GuildMatchSide> findByGuildMatchIdInOrderByGuildMatchIdAscTeamAsc(Collection<Long> guildMatchIds);

    /** For the nightly purge (D192). */
    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM guild_match_side WHERE guild_match_id IN (:ids)")
    int deleteOfMatches(@Param("ids") Collection<Long> ids);
}
