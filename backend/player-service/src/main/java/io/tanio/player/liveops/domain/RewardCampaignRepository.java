package io.tanio.player.liveops.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RewardCampaignRepository extends JpaRepository<RewardCampaign, Long> {

    @Query("select c from RewardCampaign c where c.enabled = true and c.startsAt <= :now and c.endsAt > :now order by c.id")
    List<RewardCampaign> running(@Param("now") Instant now);

    List<RewardCampaign> findAllByOrderByIdDesc();
}
