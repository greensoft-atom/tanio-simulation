package io.tanio.ranking.boards.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The copy of what others see of a player (ranking.md §6), filled by ProfileChanged. The boards show only visible cards. */
@Entity
@Table(name = "player_card")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerCard extends AssignedIdEntity<Long> {

    @Id
    private Long accountId;
    private String nickname;
    private int tag;
    private String avatar;
    private int level;
    /** At the same level, who reached it first is higher on the level board. */
    private Instant levelReachedAt;
    private int vipLevel;
    /** The guild from player-service (D173); its tag is in guild_card. */
    private Long guildId;
    /** Banned or deleted: not shown on boards; the entries stay, so an unban shows them again. */
    private boolean hidden;
    /** The statistics of a deleted account answer 404. */
    private boolean deleted;
    private long profileVersion;

    public static PlayerCard create(Long accountId) {
        PlayerCard card = new PlayerCard();
        card.accountId = accountId;
        card.nickname = "";
        card.level = 1;
        return card;
    }

    /**
     * @param at when player-service made the change: the level board orders equal levels by it
     * @return false if this version is known already (an old event that arrived late); then nothing changes
     */
    public boolean change(String nickname, int tag, String avatar, int level, int vipLevel, Long guildId, boolean hidden,
            boolean deleted, long version, Instant at) {
        if (version <= profileVersion) {
            return false;
        }
        if (levelReachedAt == null || level > this.level) {
            levelReachedAt = at;
        }
        this.nickname = nickname;
        this.tag = tag;
        this.avatar = avatar == null || avatar.isEmpty() ? null : avatar;
        this.level = level;
        this.vipLevel = vipLevel;
        this.guildId = guildId;
        this.hidden = hidden;
        this.deleted = deleted;
        this.profileVersion = version;
        return true;
    }

    @Override
    public Long getId() {
        return accountId;
    }
}
