package io.tanio.player.liveops.application;

import io.tanio.common.data.Cached;
import io.tanio.common.data.Json;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.SystemNewsRequested;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.liveops.domain.News;
import io.tanio.player.liveops.domain.NewsCategory;
import io.tanio.player.liveops.domain.NewsRepository;
import io.tanio.player.liveops.domain.NewsStatus;
import io.tanio.player.liveops.domain.Texts;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * News (liveops.md §4, D159). Players read it from memory: the published items are read again every 60 seconds and filtered by
 * time at each request, so an item that an admin scheduled shows within a minute. No paging: more than 50 items are never read.
 */
@Service
public class NewsService {

    static final int SHOWN = 50;
    /** Also scheduled ones are read, so a few more than are shown. */
    static final int READ = 200;
    static final int TITLE_LENGTH = 80;
    static final int BODY_LENGTH = 4000;
    static final int SOURCE_KEY_LENGTH = 60;
    private static final Pattern IMAGE_URL = Pattern.compile("https://[^\\s\"'<>]{1,247}");
    private static final Comparator<News> SHOWN_ORDER = Comparator.comparing(News::getPinned).reversed()
            .thenComparing(News::getPublishAt, Comparator.reverseOrder()).thenComparing(News::getId, Comparator.reverseOrder());

    private final NewsRepository news;
    private final Json json;
    private final Clock clock;
    private final Cached<List<Read>> published;

    public NewsService(NewsRepository news, Json json, Clock clock) {
        this.news = news;
        this.json = json;
        this.clock = clock;
        this.published = new Cached<>("news", clock, () -> news.published(clock.instant(), PageRequest.of(0, READ)).stream()
                .map(item -> new Read(item, CampaignInfo.texts(json, item.getTitle()), CampaignInfo.texts(json, item.getBody())))
                .collect(Collectors.toList()));
    }

    // ---------------------------------------------------------------- players

    /** What a player sees now in this language: pinned first, then the newest. */
    public NewsList visible(String language) {
        Instant now = clock.instant();
        return new NewsList(published.get().stream()
                .filter(read -> read.news.isVisible(now))
                .sorted(Comparator.comparing(read -> read.news, SHOWN_ORDER))
                .limit(SHOWN)
                .map(read -> read.item(language(language), false))
                .collect(Collectors.toList()));
    }

    public NewsItem visible(Long id, String language) {
        Instant now = clock.instant();
        return published.get().stream()
                .filter(read -> read.news.getId().equals(id) && read.news.isVisible(now))
                .findFirst()
                .map(read -> read.item(language(language), true))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NEWS_NOT_FOUND", "There's no such news item"));
    }

    private static String language(String wanted) {
        return Texts.LANGUAGES.contains(wanted) ? wanted : Texts.ENGLISH;
    }

    // ---------------------------------------------------------------- admin

    /** Every item, also drafts and old ones, newest first. */
    public PageResponse<NewsInfo> history(PageQuery page) {
        return page.answer(news.history(page.beforeId(), page.rows()), item -> NewsInfo.of(item, json), News::getId);
    }

    public NewsInfo get(Long id) {
        return NewsInfo.of(find(id), json);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public NewsInfo create(Long adminId, NewsChange wanted) {
        return save(News.byAdmin(adminId, clock.instant()), wanted);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public NewsInfo change(Long id, NewsChange wanted) {
        return save(find(id), wanted);
    }

    /**
     * A post of a service (D181), published at once or at its time, in the transaction of the event inbox: once per source key, so
     * the same event again (or another one with its key) changes nothing. The posts of its {@code ends} keys end now (D185).
     *
     * @return false if a post with this key exists already, or if it is over (it came after its expireAt)
     * @throws ApiException NEWS_INVALID for a post that can't be shown: the event is refused
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean fromSystem(SystemNewsRequested wanted) {
        String key = wanted.getSourceKey();
        if (key == null || key.trim().isEmpty() || key.length() > SOURCE_KEY_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NEWS_INVALID", "sourceKey: 1 to " + SOURCE_KEY_LENGTH + " characters");
        }
        if (wanted.getEnds() != null) {
            // first, and also when this post exists already: the same event again ends nothing new; one that starts later never shows
            wanted.getEnds().forEach(ended -> news.findBySourceKey(ended).ifPresent(n -> n.endedBySystem(clock.instant())));
        }
        if (news.existsBySourceKey(key)) {
            return false;
        }
        if (wanted.getExpireAt() != null && !wanted.getExpireAt().isAfter(clock.instant())) {
            return false; // player-service was away until after its end: nothing to show, and nothing wrong with it
        }
        NewsCategory category;
        try {
            category = NewsCategory.valueOf(String.valueOf(wanted.getCategory()));
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NEWS_INVALID", "category: one of NOTICE, EVENT, UPDATE, MAINTENANCE");
        }
        save(News.bySystem(key, clock.instant()), new NewsChange(category, wanted.getTitle(), wanted.getBody(), null, wanted.isPinned(),
                NewsStatus.PUBLISHED, wanted.getPublishAt(), wanted.getExpireAt()));
        return true;
    }

    /** Call it after the transaction. The other instances see the change after at most 60 seconds. */
    public void readAgain() {
        published.readAgain();
    }

    private NewsInfo save(News item, NewsChange wanted) {
        Instant now = clock.instant();
        try {
            if (wanted.getCategory() == null || wanted.getStatus() == null) {
                throw new IllegalArgumentException("category and status are needed");
            }
            Map<String, String> title = Texts.check("title", wanted.getTitle(), TITLE_LENGTH);
            Map<String, String> body = Texts.check("body", wanted.getBody(), BODY_LENGTH);
            String imageUrl = wanted.getImageUrl() == null || wanted.getImageUrl().trim().isEmpty() ? null : wanted.getImageUrl().trim();
            if (imageUrl != null && !IMAGE_URL.matcher(imageUrl).matches()) {
                throw new IllegalArgumentException("imageUrl: an https:// address of at most 255 characters, without spaces or quotes");
            }
            boolean keepsTime = item.getPublishAt() != null && item.getStatus() == NewsStatus.PUBLISHED;
            Instant publishAt = wanted.getPublishAt() != null ? wanted.getPublishAt() : keepsTime ? item.getPublishAt() : now;
            item.change(wanted.getCategory(), json.write(title), json.write(body), imageUrl, wanted.isPinned(), wanted.getStatus(), publishAt,
                    wanted.getExpireAt(), now);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NEWS_INVALID", e.getMessage());
        }
        return NewsInfo.of(news.save(item), json);
    }

    private News find(Long id) {
        return news.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NEWS_NOT_FOUND", "There's no such news item"));
    }

    /** What an admin sends: the complete item. An empty publishAt is now, or stays as it was for an item that is published already. */
    @Value
    public static class NewsChange {
        NewsCategory category;
        Map<String, String> title;
        Map<String, String> body;
        String imageUrl;
        boolean pinned;
        NewsStatus status;
        Instant publishAt;
        Instant expireAt;
    }

    /** An item as it was read, with its texts. */
    private static final class Read {
        final News news;
        final Map<String, String> title;
        final Map<String, String> body;

        Read(News news, Map<String, String> title, Map<String, String> body) {
            this.news = news;
            this.title = title;
            this.body = body;
        }

        NewsItem item(String language, boolean withBody) {
            return new NewsItem(news.getId(), news.getCategory(), Texts.in(title, language), withBody ? Texts.in(body, language) : null,
                    news.getImageUrl(), news.getPinned(), news.getPublishAt());
        }
    }
}
