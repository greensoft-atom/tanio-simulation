package io.tanio.lobby.contest.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.lobby.contest.application.Tournaments;
import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/http-api.md, a guild in a tournament (guild-battles.md §5.3, D186): by its leader or a vice. */
@Tag(name = "social: guild contests")
@RestController
@RequestMapping("/api/v1/social/guild/contests/{id}")
@RequiredArgsConstructor
public class TournamentController {

    private final Tournaments tournaments;

    @Getter
    @Setter
    static class EntryRequest {
        @Schema(description = "playersPerSide to playersPerSide + 3 members of the guild for guild.treasury-member-hours (24 h); any of"
                + " them may play; the first playersPerSide are the starters", example = "[1001, 1002, 1003, 1004, 1005, 1006]")
        @NotNull
        @Size(min = 1, max = 13)
        private List<Long> accountIds;
    }

    @Operation(summary = "Register my guild's roster, or change it, until registration closes; beyond maxGuilds it waits, in the order"
            + " of registration")
    @PutMapping("/entry")
    Tournaments.EntryInfo register(@CurrentAccount Long me, @PathVariable("id") long id, @Valid @RequestBody EntryRequest request) {
        return tournaments.register(me, id, request.getAccountIds());
    }

    @Operation(summary = "My guild leaves the tournament, until 5 minutes before the start")
    @DeleteMapping("/entry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(@CurrentAccount Long me, @PathVariable("id") long id) {
        tournaments.withdraw(me, id);
    }

    @Operation(summary = "My guild is present: from 20 to 5 minutes before the start. From then on until it is out it can't queue,"
            + " challenge or accept a challenge")
    @PostMapping("/check-in")
    Tournaments.EntryInfo checkIn(@CurrentAccount Long me, @PathVariable("id") long id) {
        return tournaments.checkIn(me, id);
    }
}
