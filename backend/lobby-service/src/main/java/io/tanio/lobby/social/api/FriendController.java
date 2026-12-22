package io.tanio.lobby.social.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.lobby.social.application.CardInfo;
import io.tanio.lobby.social.application.FriendRequests;
import io.tanio.lobby.social.application.FriendService;
import io.tanio.lobby.social.application.RequestAnswer;
import java.util.List;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Friends, requests, blocks and search (lobby.md §8). What is stored goes over REST; the lobby socket pushes each change to both
 * sides, and presence comes only over the socket (D137).
 */
@Tag(name = "social: friends, requests, blocks, search")
@RestController
@RequestMapping("/api/v1/social")
@RequiredArgsConstructor
public class FriendController {

    private final FriendService friends;

    @Operation(summary = "My friends with their cards, by name. Presence comes over the lobby socket (hello, presence)")
    @GetMapping("/friends")
    List<CardInfo> friends(@CurrentAccount Long me) {
        return friends.friends(me);
    }

    @Operation(summary = "Remove a friend; both sides get friend.removed. Removing someone who isn't a friend changes nothing")
    @DeleteMapping("/friends/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@CurrentAccount Long me, @PathVariable("accountId") long accountId) {
        friends.remove(me, accountId);
    }

    @Operation(summary = "My open requests, received and sent, newest first. They are open 30 days")
    @GetMapping("/friend-requests")
    FriendRequests requests(@CurrentAccount Long me) {
        return friends.requests(me);
    }

    @Operation(summary = "Ask for a friendship by nickname and tag, or by account id. If the other one asked already: friends at once")
    @PostMapping("/friend-requests")
    RequestAnswer request(@CurrentAccount Long me, @Valid @RequestBody NewFriendRequest request) {
        return friends.request(me, request.getNickname(), request.getTag(), request.getAccountId());
    }

    @Operation(summary = "The receiver accepts: both are friends and get friend.added")
    @PostMapping("/friend-requests/{id}/accept")
    CardInfo accept(@CurrentAccount Long me, @PathVariable("id") long id) {
        return friends.accept(me, id);
    }

    @Operation(summary = "The receiver declines. The sender isn't told why; the request is gone for both")
    @PostMapping("/friend-requests/{id}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@CurrentAccount Long me, @PathVariable("id") long id) {
        friends.decline(me, id);
    }

    @Operation(summary = "The sender takes the request back")
    @DeleteMapping("/friend-requests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@CurrentAccount Long me, @PathVariable("id") long id) {
        friends.cancel(me, id);
    }

    @Operation(summary = "The players I blocked, newest first")
    @GetMapping("/blocks")
    List<CardInfo> blocks(@CurrentAccount Long me) {
        return friends.blocks(me);
    }

    @Operation(summary = "Block a player: ends the friendship and the requests; no presence, chat or invites between us. At most 500")
    @PutMapping("/blocks/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(@CurrentAccount Long me, @PathVariable("accountId") long accountId) {
        friends.block(me, accountId);
    }

    @Operation(summary = "Lift a block")
    @DeleteMapping("/blocks/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(@CurrentAccount Long me, @PathVariable("accountId") long accountId) {
        friends.unblock(me, accountId);
    }

    @Operation(summary = "Find players: Name#0042 exactly, or at least 3 first letters of a nickname. At most 20")
    @GetMapping("/players/search")
    List<CardInfo> search(@CurrentAccount Long me, @RequestParam("q") String q) {
        return friends.search(me, q);
    }
}
