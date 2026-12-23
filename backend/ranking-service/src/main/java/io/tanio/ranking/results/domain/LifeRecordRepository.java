package io.tanio.ranking.results.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LifeRecordRepository extends JpaRepository<LifeRecord, UUID> {

    /** Newest first, with the index (account_id, ended_at). */
    List<LifeRecord> findByAccountIdAndEndedAtBeforeOrderByEndedAtDesc(Long accountId, Instant before, Pageable rows);

    /** The same without the empty final lives of matches (battle level 0, D171): they weren't lives. */
    List<LifeRecord> findByAccountIdAndEndedAtBeforeAndMaxLevelGreaterThanOrderByEndedAtDesc(Long accountId, Instant before, int level,
            Pageable rows);
}
