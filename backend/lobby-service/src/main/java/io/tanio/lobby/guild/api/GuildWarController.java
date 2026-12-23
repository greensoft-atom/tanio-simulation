package io.tanio.lobby.guild.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.lobby.guild.application.ChallengeInfo;
import io.tanio.lobby.guild.application.GuildBoards;
import io.tanio.lobby.guild.application.GuildChallenges;
import io.tanio.lobby.guild.application.GuildMatchInfo;
import io.tanio.lobby.guild.application.GuildMatches;
import java.util.List;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Guild War (guild-battles.md §3, §4, D175): the match history of my guild, challenges and the guild boards. Squads, the ranked queue
 * and the acceptance of a challenge go over the lobby socket (squad.*), as they are live state.
 */
@Tag(name = "social: guild war")
@RestController
@RequestMapping("/api/v1/social")
@RequiredArgsConstructor
public class GuildWarController {

    private final GuildChallenges challenges;
    private final GuildBoards boards;
    private final GuildMatches matches;

    @Operation(summary = "Any member: the guild matches of my guild, newest first, with their sides and results")
    @GetMapping("/guild/matches")
    PageResponse<GuildMatchInfo> matches(@CurrentAccount Long me, PageQuery page) {
        return matches.mine(me, page);
    }

    @Operation(summary = "The open challenges that my guild sent or got, oldest first")
    @GetMapping("/guild/challenges")
    List<ChallengeInfo> challenges(@CurrentAccount Long me) {
        return challenges.mine(me);
    }

    @Operation(summary = "Leader or vice: challenge another guild to a friendly match, 5 v 5 or 10 v 10, open 10 minutes, at most"
            + " 5 open. Its leader and vices get notify GUILD_CHALLENGE and accept with a ready squad (squad.accept)")
    @PostMapping("/guild/challenges")
    ChallengeInfo challenge(@CurrentAccount Long me, @Valid @RequestBody ChallengeRequest request) {
        return challenges.create(me, request.getGuildId(), request.getPlayersPerSide());
    }

    @Operation(summary = "Leader or vice of the challenged guild: no. Who challenged gets notify GUILD_CHALLENGE_DECLINED")
    @PostMapping("/guild/challenges/{id}/decline")
    ChallengeInfo decline(@CurrentAccount Long me, @PathVariable("id") long id) {
        return challenges.decline(me, id);
    }

    @Operation(summary = "Leader or vice of the guild that challenged: take it back")
    @PostMapping("/guild/challenges/{id}/cancel")
    ChallengeInfo cancel(@CurrentAccount Long me, @PathVariable("id") long id) {
        return challenges.cancel(me, id);
    }

    @Operation(summary = "A guild board, the top 100 with their tiers, read again after 30 s: rating (Elo of the rated wars in this"
            + " season), week or season-points (guild points of this game week or season)")
    @GetMapping("/guild-boards")
    GuildBoards.GuildBoard board(@RequestParam(name = "board", defaultValue = "rating") String board) {
        return boards.board(board);
    }
}
