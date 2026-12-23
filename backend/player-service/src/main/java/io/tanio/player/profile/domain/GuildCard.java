package io.tanio.player.profile.domain;

import io.tanio.common.data.AssignedIdEntity;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * The copy of a guild's name, tag and level (guild.md §9, D173), filled only by GuildChanged of lobby; for the profile card
 * (GET /players/{id}).
 */
@Entity
@Table(name = "guild_card")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildCard extends AssignedIdEntity<Long> {

    @Id
    private Long guildId;
    private String name;
    /** Null after disbanding: then it isn't shown. */
    private String tag;
    private int level;
    private long version;

    public static GuildCard create(long guildId) {
        GuildCard card = new GuildCard();
        card.guildId = guildId;
        card.version = -1; // lower than every version of lobby
        return card;
    }

    /** Shown on cards and boards: an active guild. */
    public boolean isShown() {
        return tag != null;
    }

    /**
     * @return false if a newer version is known already (an old event that arrived late); then nothing changes. The same version
     *         again (an admin sent all cards) is written again: it has the same values
     */
    public boolean change(String name, String tag, int level, long version) {
        if (version < this.version) {
            return false;
        }
        this.name = name;
        this.tag = tag;
        this.level = level;
        this.version = version;
        return true;
    }

    @Override
    public Long getId() {
        return guildId;
    }
}
