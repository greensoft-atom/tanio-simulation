package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.admin.application.AdminOfferService;
import io.tanio.player.shop.application.CatalogInfo;
import io.tanio.player.shop.application.OfferInfo;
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

/** docs/backend/administration.md, section 4.3, "Content". */
@Tag(name = "admin: shop offers")
@RestController
@RequestMapping("/api/v1/admin/player/offers")
@RequiredArgsConstructor
public class AdminOfferController {

    private final AdminOfferService offers;

    @Operation(summary = "All offers, also switched-off and future ones, and all items")
    @GetMapping
    CatalogInfo all() {
        return offers.all();
    }

    @Operation(summary = "A new offer")
    @PostMapping
    OfferInfo create(@CurrentAccount Long adminId, @Valid @RequestBody OfferRequest request, HttpServletRequest http) {
        return offers.create(AdminCall.of(adminId, http, request), request.toOffer());
    }

    @Operation(summary = "Change an offer or switch it off. Always send the complete offer. The item can't change")
    @PutMapping("/{id}")
    OfferInfo change(@CurrentAccount Long adminId, @PathVariable("id") Long id, @Valid @RequestBody OfferRequest request, HttpServletRequest http) {
        return offers.change(AdminCall.of(adminId, http, request), id, request.toOffer());
    }
}
