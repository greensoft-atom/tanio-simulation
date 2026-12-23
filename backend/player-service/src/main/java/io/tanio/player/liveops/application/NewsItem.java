package io.tanio.player.liveops.application;

import io.tanio.player.liveops.domain.NewsCategory;
import java.time.Instant;
import lombok.Value;

/** A news item in one language, as the client shows it. The body only in the answer of GET /news/{id}. */
@Value
public class NewsItem {
    Long id;
    NewsCategory category;
    String title;
    String body;
    String imageUrl;
    boolean pinned;
    Instant publishAt;
}
