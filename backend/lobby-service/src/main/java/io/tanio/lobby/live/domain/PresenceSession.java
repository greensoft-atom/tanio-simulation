package io.tanio.lobby.live.domain;

import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One lobby socket from connect to close (lobby.md §7), kept 90 days: who was online when, from where, with which client. */
@Entity
@Table(name = "presence_session")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PresenceSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long accountId;
    private Instant connectedAt;
    /** Null while the socket is open. */
    private Instant disconnectedAt;
    private String ip;
    private String clientVersion;
    /** CLIENT, LOST, REPLACED, SILENT, TOKEN_EXPIRED, BANNED, ADMIN, TOO_MANY_MESSAGES, BAD_MESSAGE, SLOW, LOBBY_STOP, LOBBY_RESTART. */
    private String disconnectReason;

    public static PresenceSession open(long accountId, Instant at, String ip, String clientVersion) {
        PresenceSession row = new PresenceSession();
        row.accountId = accountId;
        row.connectedAt = at;
        row.ip = ip;
        row.clientVersion = clientVersion;
        return row;
    }
}
