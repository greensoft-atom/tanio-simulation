package io.tanio.player.liveops.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RewardBoxRepository extends JpaRepository<RewardBox, Long> {

    boolean existsByAccountIdAndSourceAndSourceRef(Long accountId, BoxSource source, String sourceRef);

    Optional<RewardBox> findByAccountIdAndSourceAndSourceRef(Long accountId, BoxSource source, String sourceRef);

    @Query("select b.sourceRef from RewardBox b where b.accountId = :accountId and b.source = :source and b.sourceRef in :refs")
    List<String> refsOf(@Param("accountId") Long accountId, @Param("source") BoxSource source, @Param("refs") Collection<String> refs);

    /** Not claimed, available and not run out: newest first. */
    @Query("select b from RewardBox b where b.accountId = :accountId and b.claimedAt is null and b.availableFrom <= :now"
            + " and (b.expiresAt is null or b.expiresAt > :now) order by b.id desc")
    List<RewardBox> open(@Param("accountId") Long accountId, @Param("now") Instant now, Pageable limit);

    /** A campaign got a new end: its unclaimed boxes end then too. */
    @Modifying
    @Query("update RewardBox b set b.expiresAt = :endsAt where b.source = io.tanio.player.liveops.domain.BoxSource.CAMPAIGN"
            + " and b.sourceRef = :ref and b.claimedAt is null")
    int moveEnd(@Param("ref") String campaignRef, @Param("endsAt") Instant endsAt);

    /** Every box, newest first, for the admin. */
    @Query("select b from RewardBox b where b.accountId = :accountId and b.id < :beforeId order by b.id desc")
    List<RewardBox> history(@Param("accountId") Long accountId, @Param("beforeId") Long beforeId, Pageable limit);
}
