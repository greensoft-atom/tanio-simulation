package io.tanio.lobby.social.api;

import io.swagger.v3.oas.annotations.Operation;
import io.tanio.lobby.social.application.Catalog;
import io.tanio.lobby.social.application.CatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/social/catalog")
@RequiredArgsConstructor
public class CatalogController {

    private final CatalogService catalog;

    /** hello carries the version; the client loads the catalog only when it changed, with If-None-Match (304 without a body). */
    @Operation(summary = "The quick-chat phrases (en, ko) and emotes that are switched on, with their version as the ETag")
    @GetMapping
    ResponseEntity<Catalog> catalog() {
        Catalog current = catalog.current();
        return ResponseEntity.ok().eTag(current.getVersion()).body(current);
    }
}
