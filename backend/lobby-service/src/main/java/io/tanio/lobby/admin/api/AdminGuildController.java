package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.security.CurrentAccount;
import io.tanio.lobby.admin.application.AdminGuildService;
import io.tanio.lobby.guild.application.GuildAdminInfo;
import java.util.List;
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

/** docs/backend/administration.md, section 4.5, step 3e: guilds. Every change has an audit row; the members get guild.updated. */
@Tag(name = "admin: guilds")
@RestController
@RequestMapping("/api/v1/admin/lobby/guilds")
@RequiredArgsConstructor
public class AdminGuildController {

    private final AdminGuildService guilds;

    @Operation(summary = "Guilds of every status by id, or name or tag starting so; at most 50, the newest first")
    @GetMapping
    List<GuildAdminInfo> search(@RequestParam(name = "query", required = false) String query) {
        return guilds.search(query);
    }

    @Operation(summary = "A guild with all members (also banned ones), its open requests and invites")
    @GetMapping("/{id}")
    GuildAdminInfo details(@PathVariable("id") long id) {
        return guilds.details(id);
    }

    @Operation(summary = "Replace a bad name or tag. Tanks in rooms keep the old tag until their next ticket")
    @PostMapping("/{id}/rename")
    GuildAdminInfo rename(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody GuildRenameRequest request,
            HttpServletRequest http) {
        return guilds.rename(AdminCall.of(adminId, http, request), id, request.getName(), request.getTag());
    }

    @Operation(summary = "Make a member the leader; the old leader becomes a vice, or a member if there are 2 vices")
    @PostMapping("/{id}/leader")
    GuildAdminInfo leader(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody GuildLeaderRequest request,
            HttpServletRequest http) {
        return guilds.leader(AdminCall.of(adminId, http, request), id, request.getAccountId());
    }

    @Operation(summary = "End a guild: all members leave without the 24 h wait; name and tag are free again")
    @PostMapping("/{id}/disband")
    GuildAdminInfo disband(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return guilds.disband(AdminCall.of(adminId, http, request), id);
    }
}
