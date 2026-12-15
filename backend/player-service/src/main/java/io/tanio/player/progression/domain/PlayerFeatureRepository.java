package io.tanio.player.progression.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlayerFeatureRepository extends JpaRepository<PlayerFeature, PlayerFeature.Key> {

    /** The cannon level: the sum of all feature levels. */
    @Query("select coalesce(sum(f.level), 0) from PlayerFeature f where f.accountId = :accountId")
    long cannonLevel(@Param("accountId") Long accountId);
}
