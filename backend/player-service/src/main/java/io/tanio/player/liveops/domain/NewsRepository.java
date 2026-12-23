package io.tanio.player.liveops.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NewsRepository extends JpaRepository<News, Long> {

    /** Published and not run out at this time, also those that start later: the cache filters by time at each request. */
    @Query("select n from News n where n.status = io.tanio.player.liveops.domain.NewsStatus.PUBLISHED"
            + " and (n.expireAt is null or n.expireAt > :now) order by n.pinned desc, n.publishAt desc")
    List<News> published(@Param("now") Instant now, Pageable limit);

    boolean existsBySourceKey(String sourceKey);

    Optional<News> findBySourceKey(String sourceKey);

    /** Every item, newest first, for the admin. */
    @Query("select n from News n where n.id < :beforeId order by n.id desc")
    List<News> history(@Param("beforeId") Long beforeId, Pageable limit);
}
