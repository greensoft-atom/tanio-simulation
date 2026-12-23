package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.admin.application.AdminContentService;
import io.tanio.player.liveops.application.NewsInfo;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/administration.md, section 4.3, "Content": news (liveops.md §4, D159). */
@Tag(name = "admin: news")
@RestController
@RequestMapping("/api/v1/admin/player/news")
@RequiredArgsConstructor
public class AdminNewsController {

    private final AdminContentService content;

    @Operation(summary = "Every news item, also drafts and old ones, newest first")
    @GetMapping
    PageResponse<NewsInfo> all(PageQuery page) {
        return content.news(page);
    }

    @Operation(summary = "One news item with all languages")
    @GetMapping("/{id}")
    NewsInfo one(@PathVariable("id") Long id) {
        return content.newsItem(id);
    }

    @Operation(summary = "A new news item. PUBLISHED with a later publishAt is scheduled; players see it within a minute of that time")
    @PostMapping
    NewsInfo create(@CurrentAccount Long adminId, @Valid @RequestBody NewsRequest request, HttpServletRequest http) {
        return content.createNews(AdminCall.of(adminId, http, request), request.toChange());
    }

    @Operation(summary = "Change a news item. Always send the complete item. To take it away: status DRAFT")
    @PutMapping("/{id}")
    NewsInfo change(@CurrentAccount Long adminId, @PathVariable("id") Long id, @Valid @RequestBody NewsRequest request,
            HttpServletRequest http) {
        return content.changeNews(AdminCall.of(adminId, http, request), id, request.toChange());
    }
}
