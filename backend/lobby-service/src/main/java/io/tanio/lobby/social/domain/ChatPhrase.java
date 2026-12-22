package io.tanio.lobby.social.domain;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A quick-chat phrase (lobby.md §9): only its id goes over the network. Rows come from SQL files; an admin switches them on and off. */
@Entity
@Table(name = "chat_phrase")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatPhrase {

    /** Fixed by hand and never used again. */
    @Id
    private Integer id;
    private String code;
    /** {"en": "...", "ko": "..."} */
    @Column(columnDefinition = "json")
    private String text;
    private int sort;
    private boolean enabled;

    /** Switched on or off by an admin; the lists of the client show only enabled entries. */
    public void show(boolean newEnabled) {
        enabled = newEnabled;
    }
}
