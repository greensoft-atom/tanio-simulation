package io.tanio.player.liveops.domain;

import java.time.Instant;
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

/** Something a player can claim (liveops.md §3). The reward is copied into the box when it is made, so later changes of a rule don't change it. */
@Entity
@Table(name = "reward_box")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardBox {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    @Enumerated(EnumType.STRING)
    private BoxSource source;
    private String sourceRef;
    /** JSON in the format of Reward. */
    @Column(columnDefinition = "json")
    private String reward;
    private Instant availableFrom;
    /** Empty = never. */
    private Instant expiresAt;
    private Instant claimedAt;
    private Instant createdAt;

    public static RewardBox of(Long accountId, BoxSource source, String sourceRef, String reward, Instant expiresAt, Instant now) {
        RewardBox box = new RewardBox();
        box.accountId = accountId;
        box.source = source;
        box.sourceRef = sourceRef;
        box.reward = reward;
        box.availableFrom = now;
        box.expiresAt = expiresAt;
        box.createdAt = now;
        return box;
    }

    public boolean isClaimed() {
        return claimedAt != null;
    }

    /** Can be claimed now, if nothing else stops it (a campaign that was switched off). */
    public boolean isOpen(Instant now) {
        return !isClaimed() && !availableFrom.isAfter(now) && !isExpired(now);
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public void claim(Instant now) {
        if (!isOpen(now)) {
            throw new IllegalStateException("Box " + id + " can't be claimed now");
        }
        claimedAt = now;
    }

    /** The campaign id of a campaign box. */
    public Long campaignId() {
        return source == BoxSource.CAMPAIGN ? Long.valueOf(sourceRef) : null;
    }
}
