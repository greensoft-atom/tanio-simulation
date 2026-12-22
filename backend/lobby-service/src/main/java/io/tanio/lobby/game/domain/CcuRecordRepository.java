package io.tanio.lobby.game.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CcuRecordRepository extends JpaRepository<CcuRecord, CcuRecord.Key> {

    List<CcuRecord> findByAtMinuteGreaterThanEqualOrderByAtMinuteAscNodeAsc(Instant from);
}
