package io.tanio.lobby.contest.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import javax.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContestPrizeRepository extends JpaRepository<ContestPrize, ContestPrize.Key> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ContestPrize p where p.contestId = :contestId and p.guildId = :guildId")
    Optional<ContestPrize> lock(@Param("contestId") long contestId, @Param("guildId") long guildId);

    /** For the engine: the prizes still to pay of these contests. */
    List<ContestPrize> findByContestIdInAndPaidAtIsNullOrderByContestIdAscPlaceAsc(Collection<Long> contestIds, Pageable limit);

    boolean existsByContestIdAndPaidAtIsNull(long contestId);

    long countByContestId(long contestId);

    long countByContestIdAndPaidAtIsNotNull(long contestId);

    List<ContestPrize> findByContestIdAndGuildIdIn(long contestId, Collection<Long> guildIds);
}
