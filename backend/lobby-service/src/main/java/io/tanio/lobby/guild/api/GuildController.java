package io.tanio.lobby.guild.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.lobby.guild.application.GuildCard;
import io.tanio.lobby.guild.application.GuildCreation;
import io.tanio.lobby.guild.application.GuildJoins;
import io.tanio.lobby.guild.application.GuildService;
import io.tanio.lobby.guild.application.GuildTreasury;
import io.tanio.lobby.guild.application.JoinAnswer;
import io.tanio.lobby.guild.application.MyGuild;
import io.tanio.lobby.guild.application.MyInvites;
import io.tanio.lobby.guild.application.PayoutAnswer;
import io.tanio.lobby.guild.application.TreasuryInfo;
import java.util.List;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Guilds (guild.md §1, §7, D154). Every change is pushed to the online members as guild.updated over the lobby socket; invites,
 * requests, acceptance and kicks also come as notify. Quick chat and broadcasts of the guild go over the socket.
 */
@Tag(name = "social: guilds")
@RestController
@RequestMapping("/api/v1/social")
@RequiredArgsConstructor
public class GuildController {

    private final GuildService guilds;
    private final GuildJoins joins;
    private final GuildCreation creation;
    private final GuildTreasury treasury;
    private final IdempotentRequests requests;

    @Operation(summary = "Find active guilds: name or tag starting with the query (2 or more characters), or the biggest. At most 20")
    @GetMapping("/guilds")
    List<GuildCard> search(@RequestParam(name = "query", required = false) String query) {
        return guilds.search(query);
    }

    @Operation(summary = "The card of an active guild")
    @GetMapping("/guilds/{id}")
    GuildCard card(@PathVariable("id") long id) {
        return guilds.card(id);
    }

    @Operation(summary = "Create a guild: level 10 and 500 blue gems. Status CREATING if the gems couldn't be settled yet")
    @PostMapping("/guilds")
    MyGuild create(@CurrentAccount Long me, @Valid @RequestBody NewGuildRequest request) {
        return creation.create(me, request.getName(), request.getTag(), request.getJoinPolicy());
    }

    @Operation(summary = "My guild: members with roles and presence; open requests and invites for the leader and the vices")
    @GetMapping("/guild")
    MyGuild mine(@CurrentAccount Long me) {
        return guilds.mine(me);
    }

    @Operation(summary = "The treasury of my guild: blue gems, today's income from matches and the ledger, newest first")
    @GetMapping("/guild/treasury")
    TreasuryInfo treasury(@CurrentAccount Long me, PageQuery page) {
        return treasury.mine(me, page);
    }

    @Operation(summary = "The leader pays members from the treasury, within the daily limit per player (guild.md §3)")
    @PostMapping("/guild/treasury/distribute")
    PayoutAnswer distribute(@CurrentAccount Long me, @RequestHeader(IdempotentRequests.HEADER) String key,
            @Valid @RequestBody DistributeRequest request) {
        return requests.once(me, key, "POST /social/guild/treasury/distribute", request, PayoutAnswer.class,
                () -> treasury.distribute(me, request.toAllocations(), request.getPhraseId()));
    }

    @Operation(summary = "The leader changes the join policy or the lowest level")
    @PatchMapping("/guild")
    GuildCard settings(@CurrentAccount Long me, @Valid @RequestBody GuildSettingsRequest request) {
        return guilds.settings(me, request.getJoinPolicy(), request.getMinLevelToJoin());
    }

    @Operation(summary = "The leader disbands the guild when no other member is left. Name and tag are free again")
    @DeleteMapping("/guild")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void disband(@CurrentAccount Long me) {
        guilds.disband(me);
    }

    @Operation(summary = "Join: OPEN at once; REQUEST opens a request (7 days, at most 5 open); CLOSED only by invite")
    @PostMapping("/guilds/{id}/join-requests")
    JoinAnswer join(@CurrentAccount Long me, @PathVariable("id") long id) {
        return joins.join(me, id);
    }

    @Operation(summary = "Take my request back")
    @DeleteMapping("/guild-join-requests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelRequest(@CurrentAccount Long me, @PathVariable("id") long id) {
        joins.cancelRequest(me, id);
    }

    @Operation(summary = "The leader or a vice lets the player in; it gets notify GUILD_ACCEPTED")
    @PostMapping("/guild/join-requests/{id}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void accept(@CurrentAccount Long me, @PathVariable("id") long id) {
        joins.accept(me, id);
    }

    @Operation(summary = "The leader or a vice rejects a request")
    @PostMapping("/guild/join-requests/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(@CurrentAccount Long me, @PathVariable("id") long id) {
        joins.reject(me, id);
    }

    @Operation(summary = "The leader or a vice invites a player without a guild; it gets notify GUILD_INVITE. Open 7 days")
    @PostMapping("/guild/invites")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void invite(@CurrentAccount Long me, @Valid @RequestBody AccountRequest request) {
        joins.invite(me, request.getAccountId());
    }

    @Operation(summary = "The leader or a vice takes an invite back")
    @DeleteMapping("/guild/invites/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelInvite(@CurrentAccount Long me, @PathVariable("id") long id) {
        joins.cancelInvite(me, id);
    }

    @Operation(summary = "My open invites and my open join requests, newest first")
    @GetMapping("/guild-invites")
    MyInvites invites(@CurrentAccount Long me) {
        return joins.mine(me);
    }

    @Operation(summary = "Accept an invite: a member at once (the level and the join policy don't matter)")
    @PostMapping("/guild-invites/{id}/accept")
    GuildCard acceptInvite(@CurrentAccount Long me, @PathVariable("id") long id) {
        return joins.acceptInvite(me, id);
    }

    @Operation(summary = "Decline an invite")
    @PostMapping("/guild-invites/{id}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void declineInvite(@CurrentAccount Long me, @PathVariable("id") long id) {
        joins.declineInvite(me, id);
    }

    @Operation(summary = "Leave: 24 h before another guild. The leader gives the lead away first; a leader alone disbands the guild")
    @PostMapping("/guild/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(@CurrentAccount Long me) {
        guilds.leave(me);
    }

    @Operation(summary = "Kick: the leader anybody, a vice only members. 24 h before another guild; notify GUILD_KICKED")
    @PostMapping("/guild/members/{id}/kick")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void kick(@CurrentAccount Long me, @PathVariable("id") long id) {
        guilds.kick(me, id);
    }

    @Operation(summary = "The leader makes a member a vice (at most 2) or a vice a member")
    @PostMapping("/guild/members/{id}/role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void role(@CurrentAccount Long me, @PathVariable("id") long id, @Valid @RequestBody RoleRequest request) {
        guilds.setRole(me, id, request.getRole());
    }

    @Operation(summary = "The leader gives the lead to a member and becomes a vice (a member if there are 2 vices)")
    @PostMapping("/guild/transfer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void transfer(@CurrentAccount Long me, @Valid @RequestBody AccountRequest request) {
        guilds.transfer(me, request.getAccountId());
    }

    @Operation(summary = "Take the lead after 14 days without the leader: a vice; without vices, a member")
    @PostMapping("/guild/claim")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void claim(@CurrentAccount Long me) {
        guilds.claim(me);
    }
}
