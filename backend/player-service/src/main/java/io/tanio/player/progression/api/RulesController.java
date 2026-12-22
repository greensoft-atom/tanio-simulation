package io.tanio.player.progression.api;

import io.swagger.v3.oas.annotations.Operation;
import io.tanio.common.data.Json;
import io.tanio.common.data.Sha256;
import io.tanio.player.progression.application.GameRules;
import io.tanio.player.progression.application.RulesService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/progression")
@RequiredArgsConstructor
public class RulesController {

    private final RulesService rules;
    private final Json json;

    /** The client keeps the rules and sends their ETag as If-None-Match. If nothing changed, Spring answers 304 without a body. */
    @Operation(summary = "Levels, cannon features, tank classes, arena gems. With the header If-None-Match: 304 if nothing changed")
    @GetMapping("/rules")
    ResponseEntity<GameRules> rules() {
        GameRules answer = rules.rules();
        return ResponseEntity.ok().eTag(Sha256.of(json.write(answer))).body(answer);
    }
}
