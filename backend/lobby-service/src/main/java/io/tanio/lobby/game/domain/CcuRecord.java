package io.tanio.lobby.game.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Players online on one node in one minute (table ccu_history). */
@Entity
@Table(name = "ccu_history")
@IdClass(CcuRecord.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CcuRecord extends AssignedIdEntity<CcuRecord.Key> {

    @Id
    private Instant atMinute;
    /** game-1, game-2, …; lobby from Phase 3. */
    @Id
    private String node;
    private int players;
    private int rooms;

    public static CcuRecord of(Key key, int players, int rooms) {
        CcuRecord record = new CcuRecord();
        record.atMinute = key.getAtMinute();
        record.node = key.getNode();
        record.players = players;
        record.rooms = rooms;
        return record;
    }

    @Override
    public Key getId() {
        return new Key(atMinute, node);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Instant atMinute;
        private String node;
    }
}
