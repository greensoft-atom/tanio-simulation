package io.tanio.lobby.social.domain;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A battle command of guild leaders and vices in a room (guild.md §4, D173): only its id goes over the network, the client shows the
 * text. Rows come from SQL files; an admin switches them on and off.
 */
@Entity
@Table(name = "guild_command")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildCommand {

    /** Fixed by hand and never used again; 1 to 255 (one byte in the game protocol). */
    @Id
    private Integer id;
    private String code;
    /** {"en": "...", "ko": "..."} */
    @Column(columnDefinition = "json")
    private String text;
    /** The client asks for a point on the map. */
    private boolean needsPing;
    private int sort;
    private boolean enabled;

    /** Switched on or off by an admin; the lists of the client show only enabled entries. */
    public void show(boolean newEnabled) {
        enabled = newEnabled;
    }
}
