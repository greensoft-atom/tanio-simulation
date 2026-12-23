package io.tanio.lobby.social.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * The copy of what others see of a player (lobby.md §8), filled only by ProfileChanged of player-service (D139). A hidden card
 * (banned or deleted) is never shown to others, except in the block list of the one who blocked it. The row also has the lobby's own
 * guild_version (D173), which only {@link PlayerCardRepository} changes.
 */
@Entity
@Table(name = "player_card")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerCard extends AssignedIdEntity<Long> {

    @Id
    private Long accountId;
    private String nickname;
    private int tag;
    /** Item code; null = the standard look. */
    private String avatar;
    private int level;
    private int vipLevel;
    /** Not used: the lobby keeps the guild of a player in guild_member and in memory (GuildDirectory, D154). */
    private Long guildId;
    private boolean hidden;
    private long profileVersion;
    /** When the player opened a socket or went OFFLINE the last time; null = never since step 3a. */
    private Instant lastSeenAt;

    /** Version 0 = no ProfileChanged has arrived yet (a row made only to lock it, {@link PlayerCardRepository#insertIfMissing}). */
    public boolean isKnown() {
        return profileVersion > 0;
    }

    /** Others may see it: known, and neither banned nor deleted. */
    public boolean isVisible() {
        return isKnown() && !hidden;
    }

    /** @return false if this version is known already (an old event that arrived late); then nothing changes */
    public boolean change(String nickname, int tag, String avatar, int level, int vipLevel, boolean hidden, long version) {
        if (version <= profileVersion) {
            return false;
        }
        this.nickname = nickname;
        this.tag = tag;
        this.avatar = avatar == null || avatar.isEmpty() ? null : avatar;
        this.level = level;
        this.vipLevel = vipLevel;
        this.hidden = hidden;
        this.profileVersion = version;
        return true;
    }

    /** Name and tag as players see and type them: Name#0042. */
    public String fullName() {
        return nickname + "#" + String.format("%04d", tag);
    }

    @Override
    public Long getId() {
        return accountId;
    }
}
