package io.tanio.common.admin;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.web.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Admin endpoints that are the same in every service. The role ADMIN is checked in ApiSecurityConfig for all admin paths. */
@Tag(name = "admin: this service")
@RestController
@RequestMapping("/api/v1/admin/${tanio.service}")
@RequiredArgsConstructor
public class AdminController {

    private final AdminStatus status;
    private final AdminAudit audit;

    @Operation(summary = "Is everything healthy? Version, last result of every job, events that weren't delivered")
    @GetMapping("/status")
    ServiceStatus status() {
        return status.read();
    }

    @Operation(summary = "What admins did, newest first")
    @GetMapping("/audit")
    PageResponse<AuditEntry> audit(
            @RequestParam(name = "targetType", required = false) String targetType,
            @RequestParam(name = "targetId", required = false) String targetId,
            @RequestParam(name = "adminId", required = false) Long adminId,
            @RequestParam(name = "cursor", required = false) Long cursor,
            @RequestParam(name = "limit", required = false) Integer limit) {
        int size = PageResponse.limit(limit);
        return PageResponse.of(audit.find(targetType, targetId, adminId, cursor, size + 1), size, AuditEntry::getId);
    }
}
