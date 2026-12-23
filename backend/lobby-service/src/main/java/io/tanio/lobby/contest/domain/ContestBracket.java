package io.tanio.lobby.contest.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import java.time.Instant;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One slot of a tournament bracket (D186): round 1 is the first; slot s of a round gets the winners of slots 2s and 2s + 1 of the round
 * before (side A and side B). Made with all its rounds 5 minutes before the start; a slot with one guild only (a bye) is decided at
 * once. Its games are numbered from 1: one game, or the final's best of 3; starts_at is when its next game is due. Changed only under
 * the tournament's lock.
 */
@Entity
@Table(name = "contest_bracket")
@IdClass(ContestBracket.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContestBracket extends AssignedIdEntity<ContestBracket.Key> {

    @Id
    private Long contestId;
    @Id
    private Integer round;
    @Id
    private Integer slot;
    /** The naming strategy would make "guilda" of guildA. */
    @Column(name = "guild_a")
    private Long guildA;
    @Column(name = "guild_b")
    private Long guildB;
    @Column(name = "wins_a")
    private int winsA;
    @Column(name = "wins_b")
    private int winsB;
    private Long winnerGuildId;
    /** When its next game is due: by the schedule, or later after the slots before it. */
    private Instant startsAt;
    @Enumerated(EnumType.STRING)
    private BracketStatus status;
    private Instant decidedAt;

    public static ContestBracket of(long contestId, int round, int slot, Long guildA, Long guildB, Instant startsAt) {
        ContestBracket b = new ContestBracket();
        b.contestId = contestId;
        b.round = round;
        b.slot = slot;
        b.guildA = guildA;
        b.guildB = guildB;
        b.startsAt = startsAt;
        b.status = BracketStatus.WAITING;
        return b;
    }

    /** A guild without an opponent goes on at once. */
    public void bye(long winner, Instant now) {
        decided(winner, now);
    }

    /** The slot is over: the winner goes on; null: nobody (both are out). */
    public void decided(Long winner, Instant now) {
        winnerGuildId = winner;
        status = BracketStatus.DECIDED;
        decidedAt = now;
    }

    /** The game that comes next (1 first): one more than the games won. */
    public int gameNo() {
        return winsA + winsB + 1;
    }

    /** Its next game is due then; it waits until its squads open. */
    public void scheduled(Instant at) {
        startsAt = at;
        status = BracketStatus.WAITING;
    }

    /** The squads of its next game are open. */
    public void due() {
        status = BracketStatus.DUE;
    }

    /** Its next game is stored and starts. */
    public void playing() {
        status = BracketStatus.PLAYING;
    }

    public void wonGame(boolean sideA) {
        if (sideA) {
            winsA++;
        } else {
            winsB++;
        }
    }

    /** An admin's replay: from game 1 again, due then. */
    public void replayed(Instant at) {
        winsA = 0;
        winsB = 0;
        winnerGuildId = null;
        decidedAt = null;
        startsAt = at;
        status = BracketStatus.WAITING;
    }

    /** Side A's or side B's guild: the other side of a guild of the slot. */
    public Long opponentOf(long guildId) {
        return guildA != null && guildA == guildId ? guildB : guildA;
    }

    /** The winner of a slot of the round before takes its side here; null empties it (an admin's replay of that slot). */
    public void filled(boolean sideA, Long guildId) {
        if (sideA) {
            guildA = guildId;
        } else {
            guildB = guildId;
        }
    }

    @Override
    public Key getId() {
        return new Key(contestId, round, slot);
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long contestId;
        private Integer round;
        private Integer slot;
    }
}
