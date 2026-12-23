package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.lobby.admin.application.AdminContestService;
import io.tanio.lobby.contest.application.ContestInfo;
import io.tanio.lobby.contest.application.ContestStanding;
import java.util.List;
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

/**
 * docs/backend/administration.md, section 4.5, steps 5d and 5e: guild contests (D184, D185). The lobby makes the season contest itself;
 * the admin makes points events (a draft, then publish); tournaments come in step 5f.
 */
@Tag(name = "admin: contests")
@RestController
@RequestMapping("/api/v1/admin/lobby/contests")
@RequiredArgsConstructor
public class AdminContestController {

    private final AdminContestService contests;

    @Operation(summary = "The contests of every status, newest first")
    @GetMapping
    PageResponse<ContestInfo> list(PageQuery page) {
        return contests.list(page);
    }

    @Operation(summary = "A contest with its rules and prizes, and how many of its prize rows are paid")
    @GetMapping("/{id}")
    ContestInfo details(@PathVariable("id") long id) {
        return contests.details(id);
    }

    @Operation(summary = "The first 100 places: running, the order now with the prize it would get; from the close the places as"
            + " written, with the prize and when it was paid")
    @GetMapping("/{id}/standings")
    List<ContestStanding> standings(@PathVariable("id") long id) {
        return contests.standings(id);
    }

    @Operation(summary = "A new points event, a draft: players see it from its publish on")
    @PostMapping
    ContestInfo create(@CurrentAccount Long adminId, @Valid @RequestBody ContestCreateRequest request, HttpServletRequest http) {
        return contests.create(AdminCall.of(adminId, http, request), request.getType(), request.form());
    }

    @Operation(summary = "A change of a contest that hasn't ended (CONTEST_ENDED from its close on): a draft everything, else only"
            + " the name and the prizes (CONTEST_NOT_DRAFT)")
    @PutMapping("/{id}")
    ContestInfo change(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ContestChangeRequest request,
            HttpServletRequest http) {
        return contests.change(AdminCall.of(adminId, http, request), id, request.form());
    }

    @Operation(summary = "Publish a draft points event: it runs (counting inside its window) with a news post; CONTEST_OFF while"
            + " contest.enabled is 0")
    @PostMapping("/{id}/publish")
    ContestInfo publish(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return contests.publish(AdminCall.of(adminId, http, request), id);
    }

    @Operation(summary = "Cancel a contest that hasn't ended: no places, no prizes; a news post unless it was a draft. A cancelled"
            + " season contest isn't made again")
    @PostMapping("/{id}/cancel")
    ContestInfo cancel(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return contests.cancel(AdminCall.of(adminId, http, request), id);
    }
}
