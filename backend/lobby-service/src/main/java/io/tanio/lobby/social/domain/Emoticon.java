package io.tanio.lobby.social.domain;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** An emote (lobby.md §9): the client has the sprite; only the id goes over the network. */
@Entity
@Table(name = "emoticon")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Emoticon {

    /** Fixed by hand and never used again. */
    @Id
    private Integer id;
    private String code;
    private String sprite;
    private int sort;
    private boolean enabled;

    /** Switched on or off by an admin; the lists of the client show only enabled entries. */
    public void show(boolean newEnabled) {
        enabled = newEnabled;
    }
}
