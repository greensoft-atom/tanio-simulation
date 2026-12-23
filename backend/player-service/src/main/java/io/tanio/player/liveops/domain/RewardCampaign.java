package io.tanio.player.liveops.domain;

import io.tanio.common.data.Json;
import io.tanio.common.gamedata.Reward;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import javax.persistence.Column;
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

/**
 * A gift for many players. Each one gets its box when it looks at its boxes while the campaign runs (D159), so there's no job over
 * all accounts. Never deleted, only switched off: boxes point to it.
 */
@Entity
@Table(name = "reward_campaign")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardCampaign {

    /** Longer would let a box outlive the 90 days for which boxes are kept, and come a second time. */
    public static final Duration LONGEST = Duration.ofDays(60);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private CampaignKind kind;
    /** JSON, text per language. */
    @Column(columnDefinition = "json")
    private String name;
    private Instant startsAt;
    private Instant endsAt;
    /** JSON in the format of Reward. */
    @Column(columnDefinition = "json")
    private String reward;
    private Integer minLevel;
    /** Only accounts made before this time, for a compensation. Empty = all. */
    private Instant registeredBefore;
    private Boolean enabled;

    public static RewardCampaign of(CampaignKind kind) {
        RewardCampaign campaign = new RewardCampaign();
        campaign.kind = kind;
        return campaign;
    }

    /**
     * @throws IllegalArgumentException with the reason for the admin
     */
    public void change(CampaignKind kind, Map<String, String> name, Instant startsAt, Instant endsAt, Reward reward, int minLevel,
            Instant registeredBefore, boolean enabled, Instant now, Json json) {
        if (kind == null || startsAt == null || endsAt == null) {
            throw new IllegalArgumentException("kind, startsAt and endsAt are needed");
        }
        if (kind != this.kind) {
            throw new IllegalArgumentException("kind: a campaign stays " + this.kind + ". For another kind make a new campaign");
        }
        if (!endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("endsAt must be after startsAt");
        }
        if (Duration.between(startsAt, endsAt).compareTo(LONGEST) > 0) {
            throw new IllegalArgumentException("A campaign lasts at most " + LONGEST.toDays() + " days");
        }
        if (this.startsAt != null && !this.startsAt.isAfter(now) && !this.startsAt.equals(startsAt)) {
            throw new IllegalArgumentException("startsAt: the campaign has started, its start can't move any more");
        }
        if (this.startsAt == null && endsAt.isBefore(now)) {
            throw new IllegalArgumentException("endsAt is in the past");
        }
        if (registeredBefore != null && kind != CampaignKind.COMPENSATION) {
            throw new IllegalArgumentException("registeredBefore: only for a compensation");
        }
        if (minLevel < 1) {
            throw new IllegalArgumentException("minLevel must be 1 or more");
        }
        this.name = json.write(name);
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.reward = json.write(reward.toJson());
        this.minLevel = minLevel;
        this.registeredBefore = registeredBefore;
        this.enabled = enabled;
    }

    public boolean isRunning(Instant now) {
        return enabled && !startsAt.isAfter(now) && endsAt.isAfter(now);
    }

    /** @param level the player's level now; @param createdAt when the player was made */
    public boolean isFor(int level, Instant createdAt) {
        return level >= minLevel && (registeredBefore == null || createdAt.isBefore(registeredBefore));
    }
}
