package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.admin.application.AdminPlayerService;
import io.tanio.player.admin.application.PlayerDetails;
import io.tanio.player.liveops.application.BoxInfo;
import io.tanio.player.liveops.application.QuestsInfo;
import io.tanio.player.profile.application.PlayerInfo;
import io.tanio.player.shop.application.BattleUseInfo;
import io.tanio.player.shop.application.PurchaseInfo;
import io.tanio.player.wallet.application.WalletEntry;
import java.time.LocalDate;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/administration.md, section 4.3. The role ADMIN is checked in ApiSecurityConfig for all admin paths. */
@Tag(name = "admin: players")
@RestController
@RequestMapping("/api/v1/admin/player/players")
@RequiredArgsConstructor
public class AdminPlayerController {

    private final AdminPlayerService players;
    private final IdempotentRequests requests;

    @Operation(summary = "Search players, newest first. The beginning of the nickname, or a complete name like Tank48213#0042")
    @GetMapping
    PageResponse<PlayerInfo> search(
            @RequestParam(name = "nickname", required = false) String nickname, PageQuery page) {
        return players.search(nickname, page);
    }

    @Operation(summary = "One player: name, level, cannon, tank classes, gems, VIP, items, loadout. The id is the account id")
    @GetMapping("/{id}")
    PlayerDetails details(@PathVariable("id") Long id) {
        return players.details(id);
    }

    @Operation(summary = "Every gem movement of the player, newest first")
    @GetMapping("/{id}/wallet-history")
    PageResponse<WalletEntry> walletHistory(@PathVariable("id") Long id, PageQuery page) {
        return players.walletHistory(id, page);
    }

    @Operation(summary = "What the player bought, newest first")
    @GetMapping("/{id}/purchases")
    PageResponse<PurchaseInfo> purchases(@PathVariable("id") Long id, PageQuery page) {
        return players.purchases(id, page);
    }

    @Operation(summary = "Equipment that battles took out of the inventory, one row per life and item, newest first. Kept 60 days")
    @GetMapping("/{id}/battle-uses")
    PageResponse<BattleUseInfo> battleUses(@PathVariable("id") Long id, PageQuery page) {
        return players.battleUses(id, page);
    }

    @Operation(summary = "The player's quests of a game day (day: 2027-01-04, empty = today) and every overall quest it has started,"
            + " also claimed and switched-off ones. Daily rows are kept 14 days")
    @GetMapping("/{id}/quests")
    QuestsInfo quests(@PathVariable("id") Long id,
            @RequestParam(name = "day", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day) {
        return players.quests(id, day);
    }

    @Operation(summary = "Every reward box of the player, also claimed and old ones, newest first. Kept 90 days")
    @GetMapping("/{id}/boxes")
    PageResponse<BoxInfo> boxes(@PathVariable("id") Long id, PageQuery page) {
        return players.boxes(id, page);
    }

    @Operation(summary = "A gift box for the player, with gems, exp and countable items; the player opens it. The normal way to say sorry")
    @PostMapping("/{id}/boxes")
    BoxInfo giveBox(@CurrentAccount Long adminId, @PathVariable("id") Long id,
            @RequestHeader(IdempotentRequests.HEADER) String key, @Valid @RequestBody BoxRequest request, HttpServletRequest http) {
        return requests.once(adminId, key, "POST /admin/player/players/" + id + "/boxes", request, BoxInfo.class,
                () -> players.giveBox(AdminCall.of(adminId, http, request), id, request.getReward(), request.getExpiresAt()));
    }

    @Operation(summary = "Give or take gems, for corrections. The balance can't go below 0")
    @PostMapping("/{id}/gems")
    PlayerDetails changeGems(@CurrentAccount Long adminId, @PathVariable("id") Long id,
            @RequestHeader(IdempotentRequests.HEADER) String key, @Valid @RequestBody ChangeGemsRequest request, HttpServletRequest http) {
        return requests.once(adminId, key, "POST /admin/player/players/" + id + "/gems", request, PlayerDetails.class,
                () -> players.changeGems(AdminCall.of(adminId, http, request), id, request.getCurrency(), request.getAmount()));
    }

    @Operation(summary = "Replace a bad nickname with Tank + 5 digits. The player can choose a new one at once")
    @PostMapping("/{id}/nickname-reset")
    PlayerDetails resetNickname(@CurrentAccount Long adminId, @PathVariable("id") Long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return players.resetNickname(AdminCall.of(adminId, http, request), id);
    }

    @Operation(summary = "Give or take items, also exp boxes, packages and tank classes. The required level doesn't matter here")
    @PostMapping("/{id}/items")
    PlayerDetails changeItems(@CurrentAccount Long adminId, @PathVariable("id") Long id,
            @RequestHeader(IdempotentRequests.HEADER) String key, @Valid @RequestBody ChangeItemsRequest request, HttpServletRequest http) {
        return requests.once(adminId, key, "POST /admin/player/players/" + id + "/items", request, PlayerDetails.class,
                () -> players.changeItems(AdminCall.of(adminId, http, request), id, request.getItemId(), request.getQuantity()));
    }
}
