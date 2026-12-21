package io.tanio.common.admin;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.events.OutboxEntry;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageResponse;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "admin: this service")
@RestController
@RequestMapping("/api/v1/admin/${tanio.service}/events")
@RequiredArgsConstructor
public class AdminEventsController {

    private final AdminEvents events;

    @Operation(summary = "Events for other services. DEAD = refused 20 times, somebody must look at them")
    @GetMapping
    PageResponse<OutboxEntry> find(
            @RequestParam(name = "status", defaultValue = "DEAD") OutboxEntry.Status status,
            @RequestParam(name = "cursor", required = false) Long cursor,
            @RequestParam(name = "limit", required = false) Integer limit) {
        return events.find(status, cursor, PageResponse.limit(limit));
    }

    @Operation(summary = "Send a DEAD event again, after the reason of the refusal is repaired")
    @PostMapping("/{id}/retry")
    OutboxEntry retry(@CurrentAccount Long adminId, @PathVariable("id") Long id,
            @Valid @RequestBody ReasonRequest request, HttpServletRequest http) {
        return events.sendAgain(AdminCall.of(adminId, http, request), id);
    }
}
