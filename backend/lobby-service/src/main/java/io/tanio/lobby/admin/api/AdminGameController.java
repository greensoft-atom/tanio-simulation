package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.security.CurrentAccount;
import io.tanio.lobby.admin.application.AdminGameService;
import io.tanio.lobby.admin.application.KickInfo;
import io.tanio.lobby.admin.application.NodeInfo;
import io.tanio.lobby.admin.application.OnlineInfo;
import io.tanio.lobby.admin.application.PlayerPlaceInfo;
import io.tanio.lobby.game.application.CcuRow;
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

/**
 * docs/backend/administration.md, section 4.5. The role ADMIN is checked in ApiSecurityConfig for all admin paths. The switches
 * mode.FFA.enabled, bots.enabled and bots.fill-to: PUT /api/v1/admin/lobby/settings/(name).
 */
@Tag(name = "admin: game-servers and players online")
@RestController
@RequestMapping("/api/v1/admin/lobby")
@RequiredArgsConstructor
public class AdminGameController {

    private final AdminGameService game;

    @Operation(summary = "Players with a tank in a game: all, per mode and per game-server")
    @GetMapping("/online")
    OnlineInfo online() {
        return game.online();
    }

    @Operation(summary = "Every game-server: up or down, and its last status (state, game data version, rooms, workers, spool, switches)")
    @GetMapping("/rooms")
    List<NodeInfo> rooms() {
        return game.rooms();
    }

    @Operation(summary = "Players online per game-server and minute, oldest first (1 to 31 days)")
    @GetMapping("/ccu")
    List<CcuRow> ccu(@RequestParam(name = "days", defaultValue = "7") int days) {
        return game.ccu(days);
    }

    @Operation(summary = "Where a player is now: game-server, room, mode, connected. The id is the account id")
    @GetMapping("/players/{id}")
    PlayerPlaceInfo player(@PathVariable("id") long id) {
        return game.place(id);
    }

    @Operation(summary = "End the player's game: the life ends with KICKED and is saved. The player may come back; to stop that, ban")
    @PostMapping("/players/{id}/kick")
    KickInfo kick(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return game.kick(AdminCall.of(adminId, http, request), id);
    }
}
