package io.tanio.lobby.guild.domain;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One of the 20 guild levels (guild.md §2), seed data. */
@Entity
@Table(name = "guild_level_rule")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildLevelRule {

    @Id
    private Integer level;
    private long expToNext;
    private int memberCap;
    /** Phase 4 (guild.md §3). */
    private int treasuryBonusPct;
}
