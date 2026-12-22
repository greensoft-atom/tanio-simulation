package io.tanio.ranking.results.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.error.ApiException;
import io.tanio.game.result.LifeResult;
import io.tanio.ranking.results.application.ResultService;
import io.tanio.ranking.results.application.TakeAnswer;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** For the game-servers only, with X-Internal-Token; nginx never forwards /internal/**. */
@Tag(name = "internal: results")
@RestController
@RequestMapping("/internal/results")
@RequiredArgsConstructor
public class ResultController {

    private final ResultService results;

    @Operation(summary = "Results of lives from a spool file, at most 500. Each one is stored once; a wrong one is refused alone")
    @PostMapping
    TakeAnswer take(@RequestBody List<LifeResult> body) {
        if (body.size() > ResultService.MAX_RESULTS) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "RESULTS_TOO_MANY", "At most " + ResultService.MAX_RESULTS + " results per call");
        }
        return results.take(body);
    }
}
