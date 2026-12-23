package io.tanio.lobby.contest.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContestBracketRepository extends JpaRepository<ContestBracket, ContestBracket.Key> {

    List<ContestBracket> findByContestIdOrderByRoundAscSlotAsc(long contestId);
}
