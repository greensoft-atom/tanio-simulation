package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.player.liveops.application.NewsService.NewsChange;
import io.tanio.player.liveops.domain.NewsCategory;
import io.tanio.player.liveops.domain.NewsStatus;
import java.time.Instant;
import java.util.Map;
import javax.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** A complete news item. Plain text, never HTML. */
@Getter
@Setter
class NewsRequest extends ReasonRequest {

    @NotNull
    private NewsCategory category;
    @Schema(description = "Per language: en is needed, ko is optional. At most 80 characters")
    private Map<String, String> title;
    @Schema(description = "Per language: en is needed, ko is optional. At most 4000 characters")
    private Map<String, String> body;
    @Schema(description = "https:// only, or empty")
    private String imageUrl;
    @NotNull
    private Boolean pinned;
    @NotNull
    private NewsStatus status;
    @Schema(description = "Empty = now, or as it was. A later time schedules the item")
    private Instant publishAt;
    @Schema(description = "Empty = never")
    private Instant expireAt;

    NewsChange toChange() {
        return new NewsChange(category, title, body, imageUrl, pinned, status, publishAt, expireAt);
    }
}
