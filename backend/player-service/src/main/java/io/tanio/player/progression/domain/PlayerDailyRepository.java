package io.tanio.player.progression.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerDailyRepository extends JpaRepository<PlayerDaily, PlayerDaily.Key> {
}
