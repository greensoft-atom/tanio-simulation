package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.admin.application.AdminContentService;
import io.tanio.player.liveops.application.CampaignInfo;
import java.util.List;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/administration.md, section 4.3, "Content": gift campaigns (liveops.md §3, D159). */
@Tag(name = "admin: campaigns")
@RestController
@RequestMapping("/api/v1/admin/player/campaigns")
@RequiredArgsConstructor
public class AdminCampaignController {

    private final AdminContentService content;
    private final IdempotentRequests requests;

    @Operation(summary = "Every campaign, also switched-off and old ones, newest first")
    @GetMapping
    List<CampaignInfo> all() {
        return content.campaigns();
    }

    @Operation(summary = "A new campaign, with an Idempotency-Key: HOLIDAY for every player of the level, COMPENSATION optionally only for accounts made before a time."
            + " Each player gets its box when it looks at its boxes while the campaign runs")
    @PostMapping
    CampaignInfo create(@CurrentAccount Long adminId, @RequestHeader(IdempotentRequests.HEADER) String key,
            @Valid @RequestBody CampaignRequest request, HttpServletRequest http) {
        return requests.once(adminId, key, "POST /admin/player/campaigns", request, CampaignInfo.class,
                () -> content.createCampaign(AdminCall.of(adminId, http, request), request.toChange()));
    }

    @Operation(summary = "Change a campaign or switch it off. Always send the complete campaign. Switched off, its unclaimed boxes"
            + " can't be claimed either. The start can't move once the campaign has started")
    @PutMapping("/{id}")
    CampaignInfo change(@CurrentAccount Long adminId, @PathVariable("id") Long id, @Valid @RequestBody CampaignRequest request,
            HttpServletRequest http) {
        return content.changeCampaign(AdminCall.of(adminId, http, request), id, request.toChange());
    }
}
