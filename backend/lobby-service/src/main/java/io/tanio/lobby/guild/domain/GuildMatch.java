package io.tanio.lobby.guild.domain;

import io.tanio.game.data.Mode;
import io.tanio.game.data.RuleSet;
import java.time.Instant;
import java.util.UUID;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Type;

/**
 * One guild match (guild-battles.md §7, D175): its sides and players are rows of their own. {@code rated} and {@code paid} are decided
 * when it is made. Every change after that locks this row first, so a result, the timeout and an admin end it only once.
 */
@Entity
@Table(name = "guild_match")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildMatch {

    /** End reasons of the lobby; the others are those of the room (GOAL, TIME, FORFEIT, VOID, DRAIN). */
    public static final String NO_ROOM = "NO_ROOM";
    /** The start failed after the match was stored: a starter banned meanwhile, the database, a bug. */
    public static final String START_FAILED = "START_FAILED";
    public static final String TIMEOUT = "TIMEOUT";
    public static final String ADMIN = "ADMIN";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private GuildMatchKind kind;
    private int playersPerSide;
    @Enumerated(EnumType.STRING)
    private RuleSet ruleSet;
    @Enumerated(EnumType.STRING)
    private StatPolicy statPolicy;
    private boolean rated;
    private boolean paid;
    private Long contestId;
    private Integer bracketRound;
    private Integer bracketSlot;
    private Integer gameNo;
    private int attempt;
    @Enumerated(EnumType.STRING)
    private GuildMatchStatus status;
    private Integer node;
    private String roomId;
    /** The match in ranking (match_result); null until a result came. */
    @Type(type = "uuid-binary")
    private UUID matchId;
    private Instant scheduledAt;
    private Instant startedAt;
    private Instant endedAt;
    /** The latest moment its result is expected; 10 minutes later the timeout makes it VOID. */
    private Instant deadlineAt;
    private String endReason;
    private Instant createdAt;

    /**
     * @param ruleSet  of the mode of the kind (D183)
     * @param deadline the start, the warm-up, the time limit, the overtime and the end screen
     */
    public static GuildMatch created(GuildMatchKind kind, int playersPerSide, RuleSet ruleSet, StatPolicy statPolicy, boolean rated,
            boolean paid, Instant deadline, Instant now) {
        GuildMatch m = new GuildMatch();
        m.kind = kind;
        m.playersPerSide = playersPerSide;
        if (!ruleSet.fits(m.mode())) {
            throw new IllegalArgumentException("The rule set " + ruleSet + " in a " + kind + " match");
        }
        m.ruleSet = ruleSet;
        m.statPolicy = statPolicy;
        m.rated = rated;
        m.paid = paid;
        m.attempt = 1;
        m.status = GuildMatchStatus.CREATED;
        m.deadlineAt = deadline;
        m.createdAt = now;
        return m;
    }

    /** A game of a tournament (D186): its slot of the bracket, the game of the slot (a final has up to 3) and its attempt. */
    public void inContest(long contestId, int round, int slot, int gameNo, int attempt) {
        this.contestId = contestId;
        this.bracketRound = round;
        this.bracketSlot = slot;
        this.gameNo = gameNo;
        this.attempt = attempt;
    }

    public boolean isFriendly() {
        return kind == GuildMatchKind.CHALLENGE;
    }

    /** The mode of its room: GUILD_CLASH for a clash, else GUILD_WAR. */
    public Mode mode() {
        return kind == GuildMatchKind.CLASH ? Mode.GUILD_CLASH : Mode.GUILD_WAR;
    }

    public void reserved(int node, String roomId, Instant now) {
        this.status = GuildMatchStatus.RESERVED;
        this.node = node;
        this.roomId = roomId;
        this.startedAt = now;
    }

    /** A result of the room: GOAL, TIME or FORFEIT. */
    public void finished(UUID matchId, String endReason, Instant endedAt) {
        this.status = GuildMatchStatus.FINISHED;
        this.matchId = matchId;
        this.endReason = endReason;
        this.endedAt = endedAt;
    }

    /** @param matchId the result of the room (VOID, DRAIN), else null */
    public void voided(UUID matchId, String endReason, Instant endedAt) {
        this.status = GuildMatchStatus.VOID;
        this.matchId = matchId;
        this.endReason = endReason;
        this.endedAt = endedAt;
    }
}
