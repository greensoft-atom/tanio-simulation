package io.tanio.player.liveops.application;

import io.tanio.common.data.Json;
import io.tanio.player.liveops.domain.News;
import io.tanio.player.liveops.domain.NewsCategory;
import io.tanio.player.liveops.domain.NewsStatus;
import java.time.Instant;
import java.util.Map;
import lombok.Value;

/** A news item with all languages, for the admin. */
@Value
public class NewsInfo {
    Long id;
    NewsCategory category;
    Map<String, String> title;
    Map<String, String> body;
    String imageUrl;
    boolean pinned;
    NewsStatus status;
    Instant publishAt;
    Instant expireAt;
    String authorType;
    Long createdBy;
    Instant createdAt;
    Instant updatedAt;

    static NewsInfo of(News news, Json json) {
        return new NewsInfo(news.getId(), news.getCategory(), CampaignInfo.texts(json, news.getTitle()), CampaignInfo.texts(json, news.getBody()),
                news.getImageUrl(), news.getPinned(), news.getStatus(), news.getPublishAt(), news.getExpireAt(), news.getAuthorType(),
                news.getCreatedBy(), news.getCreatedAt(), news.getUpdatedAt());
    }
}
