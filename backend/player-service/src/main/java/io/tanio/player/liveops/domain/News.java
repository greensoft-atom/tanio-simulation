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

/** One news item (liveops.md §4). Players see it while it is published, from publish_at until expire_at. */
@Entity
@Table(name = "news")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class News {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private NewsCategory category;
    /** JSON, text per language. */
    @Column(columnDefinition = "json")
    private String title;
    @Column(columnDefinition = "json")
    private String body;
    private String imageUrl;
    private Boolean pinned;
    @Enumerated(EnumType.STRING)
    private NewsStatus status;
    private Instant publishAt;
    /** Empty = never. */
    private Instant expireAt;
    /** ADMIN, or SYSTEM for posts of the services (D181). */
    private String authorType;
    /** Only for a post of the system: its key, unique. */
    private String sourceKey;
    private Long createdBy;
    private Instant createdAt;
    private Instant updatedAt;

    public static News byAdmin(Long adminId, Instant now) {
        News news = new News();
        news.authorType = "ADMIN";
        news.createdBy = adminId;
        news.createdAt = now;
        return news;
    }

    /** A post of a service (SystemNewsRequested): no admin, and the sender's key. */
    public static News bySystem(String sourceKey, Instant now) {
        News news = new News();
        news.authorType = "SYSTEM";
        news.sourceKey = sourceKey;
        news.createdAt = now;
        return news;
    }

    /** @throws IllegalArgumentException with the reason for the admin */
    public void change(NewsCategory category, String title, String body, String imageUrl, boolean pinned, NewsStatus status,
            Instant publishAt, Instant expireAt, Instant now) {
        if (expireAt != null && !expireAt.isAfter(publishAt)) {
            throw new IllegalArgumentException("expireAt must be after publishAt");
        }
        this.category = category;
        this.title = title;
        this.body = body;
        this.imageUrl = imageUrl;
        this.pinned = pinned;
        this.status = status;
        this.publishAt = publishAt;
        this.expireAt = expireAt;
        this.updatedAt = now;
    }

    /** The sender ends it (SystemNewsRequested.ends): not shown from now on; one that ended earlier keeps its time. */
    public void endedBySystem(Instant now) {
        if (expireAt == null || expireAt.isAfter(now)) {
            expireAt = now;
            updatedAt = now;
        }
    }

    public boolean isVisible(Instant now) {
        return status == NewsStatus.PUBLISHED && !publishAt.isAfter(now) && (expireAt == null || expireAt.isAfter(now));
    }
}
