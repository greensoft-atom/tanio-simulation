package io.tanio.player.progression.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlayerTankClassRepository extends JpaRepository<PlayerTankClass, PlayerTankClass.Key> {

    long countByAccountIdAndSource(Long accountId, UnlockSource source);

    List<PlayerTankClass> findByAccountId(Long accountId);
}
