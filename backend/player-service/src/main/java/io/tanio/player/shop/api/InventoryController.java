package io.tanio.player.shop.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.shop.application.InventoryInfo;
import io.tanio.player.shop.application.InventoryService;
import io.tanio.player.shop.application.LoadoutInfo;
import io.tanio.player.shop.application.LoadoutService;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "inventory")
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventory;
    private final LoadoutService loadouts;

    @Operation(summary = "My items. The names and pictures are in the shop catalog")
    @GetMapping("/inventory")
    InventoryInfo inventory(@CurrentAccount Long accountId) {
        return inventory.info(accountId);
    }

    @Operation(summary = "Change what I wear and take into battle. Always send everything: what is missing becomes the standard look "
            + "or an empty slot")
    @PutMapping("/loadout")
    LoadoutInfo loadout(@CurrentAccount Long accountId, @Valid @RequestBody LoadoutRequest request) {
        return loadouts.change(accountId, request.toLoadout());
    }
}
