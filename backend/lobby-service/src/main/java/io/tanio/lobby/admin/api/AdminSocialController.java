package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.security.CurrentAccount;
import io.tanio.lobby.admin.application.AdminSocialService;
import io.tanio.lobby.live.application.PartyService;
import io.tanio.lobby.live.application.SquadService;
import io.tanio.lobby.live.application.SocketInfo;
import io.tanio.lobby.social.application.Relations;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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

/** docs/backend/administration.md, section 4.5, step 3a: the lobby socket and the friends of a player. */
@Tag(name = "admin: lobby sockets and friends")
@RestController
@RequestMapping("/api/v1/admin/lobby")
@RequiredArgsConstructor
public class AdminSocialController {

    private final AdminSocialService social;

    @Operation(summary = "A message to everybody with a lobby socket (notify NOTICE). The answer says how many got it")
    @PostMapping("/notices")
    Map<String, Integer> notice(@CurrentAccount Long adminId, @Valid @RequestBody NoticeRequest request, HttpServletRequest http) {
        return Collections.singletonMap("receivers", social.notice(AdminCall.of(adminId, http, request), request.getText()));
    }

    @Operation(summary = "The open lobby sockets, the oldest first: account, since, IP, client, game data, last message, presence")
    @GetMapping("/sockets")
    List<SocketInfo> sockets() {
        return social.sockets();
    }

    @Operation(summary = "Close a player's lobby socket with 4410; the client reconnects after a minute. To keep it out, ban")
    @PostMapping("/sockets/{accountId}/close")
    Map<String, Boolean> close(@CurrentAccount Long adminId, @PathVariable("accountId") long accountId,
            @Valid @RequestBody ReasonRequest request, HttpServletRequest http) {
        return Collections.singletonMap("closed", social.closeSocket(AdminCall.of(adminId, http, request), accountId));
    }

    @Operation(summary = "A player's friends, open requests and blocks, also hidden players, and how many blocked this player")
    @GetMapping("/players/{id}/friends")
    Relations friends(@PathVariable("id") long id) {
        return social.relations(id);
    }

    @Operation(summary = "End a friendship; both players get friend.removed")
    @PostMapping("/players/{id}/friends/{friendId}/remove")
    Map<String, Boolean> removeFriend(@CurrentAccount Long adminId, @PathVariable("id") long id, @PathVariable("friendId") long friendId,
            @Valid @RequestBody ReasonRequest request, HttpServletRequest http) {
        social.removeFriend(AdminCall.of(adminId, http, request), id, friendId);
        return Collections.singletonMap("done", true);
    }

    @Operation(summary = "Switch a quick-chat phrase, an emote or a guild battle command on or off; the lobby uses it at once, phones"
            + " after their next hello")
    @PutMapping("/catalog/{kind:phrases|emotes|commands}/{id}")
    Map<String, Boolean> catalogEntry(@CurrentAccount Long adminId, @PathVariable("kind") String kind, @PathVariable("id") int id,
            @Valid @RequestBody CatalogEntryRequest request, HttpServletRequest http) {
        return Collections.singletonMap("found", social.setCatalogEntry(AdminCall.of(adminId, http, request), kind, id,
                request.getEnabled()));
    }

    @Operation(summary = "The parties in the lobby's memory, the oldest first: leader and members with their cards")
    @GetMapping("/parties")
    List<PartyService.PartyInfo> parties() {
        return social.parties();
    }

    @Operation(summary = "End a party: every member gets party.gone with BROKEN")
    @PostMapping("/parties/{id}/break")
    Map<String, Boolean> breakParty(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return Collections.singletonMap("broken", social.breakParty(AdminCall.of(adminId, http, request), id));
    }

    @Operation(summary = "The Guild War squads in the lobby's memory, the oldest first: state and members with their cards")
    @GetMapping("/squads")
    List<SquadService.SquadInfo> squads() {
        return social.squads();
    }

    @Operation(summary = "End a squad: every member gets squad.gone with BROKEN; a guild match it plays goes on")
    @PostMapping("/squads/{id}/break")
    Map<String, Boolean> breakSquad(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return Collections.singletonMap("broken", social.breakSquad(AdminCall.of(adminId, http, request), id));
    }
}
