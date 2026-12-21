package io.tanio.player.shop.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.data.Json;
import io.tanio.common.data.Sha256;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.shop.application.CatalogInfo;
import io.tanio.player.shop.application.PurchaseResult;
import io.tanio.player.shop.application.ShopService;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "shop")
@RestController
@RequestMapping("/api/v1/shop")
@RequiredArgsConstructor
public class ShopController {

    private final ShopService shop;
    private final IdempotentRequests requests;
    private final Json json;

    /** The client keeps the catalog and sends its ETag as If-None-Match. If nothing changed, Spring answers 304 without a body. */
    @Operation(summary = "All items, and the offers that are on sale now. With the header If-None-Match: 304 if nothing changed")
    @GetMapping("/catalog")
    ResponseEntity<CatalogInfo> catalog() {
        CatalogInfo catalog = shop.catalog();
        return ResponseEntity.ok().eTag(Sha256.of(json.write(catalog))).body(catalog);
    }

    @Operation(summary = "Buy an offer. Exp boxes and packages are opened at once")
    @PostMapping("/purchase")
    PurchaseResult purchase(@CurrentAccount Long accountId, @RequestHeader(IdempotentRequests.HEADER) String key,
            @Valid @RequestBody PurchaseRequest request) {
        return requests.once(accountId, key, "POST /shop/purchase", request, PurchaseResult.class,
                () -> shop.purchase(accountId, request.getOfferId(), request.getCurrency(), request.getExpectedPrice()));
    }
}
