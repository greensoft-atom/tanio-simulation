package io.tanio.lobby.play.api;

import io.swagger.v3.oas.annotations.Operation;
import io.tanio.common.security.CurrentAccount;
import io.tanio.lobby.play.application.PlayAnswer;
import io.tanio.lobby.play.application.PlayService;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/play")
@RequiredArgsConstructor
public class PlayController {

    private final PlayService play;

    @Operation(summary = "A seat in a game and the ticket for it, valid 30 s. Then open wsPath and send Hello with the ticket. "
            + "With friendId: a seat in the room where that friend plays this mode now")
    @PostMapping
    PlayAnswer play(@CurrentAccount Long accountId, @Valid @RequestBody PlayRequest request) {
        return play.play(accountId, request.getMode(), request.getGameDataVersion(), request.getFriendId());
    }
}
