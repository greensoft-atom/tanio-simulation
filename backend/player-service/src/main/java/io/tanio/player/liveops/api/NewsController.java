package io.tanio.player.liveops.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.Json;
import io.tanio.common.data.Sha256;
import io.tanio.player.liveops.application.NewsItem;
import io.tanio.player.liveops.application.NewsList;
import io.tanio.player.liveops.application.NewsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** News (liveops.md §4). Without login, so the title screen can show it. */
@Tag(name = "news")
@RestController
@RequestMapping("/api/v1/news")
@RequiredArgsConstructor
public class NewsController {

    private final NewsService news;
    private final Json json;

    @Operation(summary = "The news that is visible now, pinned first, then the newest; at most 50, without the body. lang: en or ko"
            + " (English if a text is missing). With the header If-None-Match: 304 if nothing changed")
    @GetMapping
    ResponseEntity<NewsList> list(@RequestParam(name = "lang", defaultValue = "en") String language) {
        NewsList list = news.visible(language);
        return ResponseEntity.ok().eTag(Sha256.of(json.write(list))).body(list);
    }

    @Operation(summary = "One news item with its body")
    @GetMapping("/{id}")
    NewsItem one(@PathVariable("id") Long id, @RequestParam(name = "lang", defaultValue = "en") String language) {
        return news.visible(id, language);
    }
}
