package io.tanio.player.progression.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerTankClassRepository extends JpaRepository<PlayerTankClass, PlayerTankClass.Key> {

    long countByAccountIdAndSource(Long accountId, PlayerTankClass.Source source);
}
