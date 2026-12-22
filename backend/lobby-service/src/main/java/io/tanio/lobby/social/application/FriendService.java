package io.tanio.lobby.social.application;

import io.tanio.common.data.LikePattern;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.social.domain.Block;
import io.tanio.lobby.social.domain.BlockRepository;
import io.tanio.lobby.social.domain.FriendRequest;
import io.tanio.lobby.social.domain.FriendRequestRepository;
import io.tanio.lobby.social.domain.Friendship;
import io.tanio.lobby.social.domain.FriendshipRepository;
import io.tanio.lobby.social.domain.PlayerCard;
import io.tanio.lobby.social.domain.PlayerCardRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Friends, requests and blocks (lobby.md §8, D139). Every change between two players locks both cards, the lower account id first,
 * so the limits hold and two crossing requests become one friendship. After the commit the module live pushes {@link FriendNews}.
 */
@Service
@RequiredArgsConstructor
public class FriendService {

    public static final int MAX_FRIENDS = 200;
    public static final int MAX_OUTGOING_REQUESTS = 50;
    public static final int MAX_BLOCKS = 500;
    public static final Duration REQUEST_LIFETIME = Duration.ofDays(30);
    private static final int SEARCH_ROWS = 20;
    private static final int SEARCH_MIN_LENGTH = 3;
    private static final Pattern FULL_NAME = Pattern.compile("(.+)#(\\d{4})");

    private final PlayerCardRepository cards;
    private final FriendshipRepository friendships;
    private final FriendRequestRepository requests;
    private final BlockRepository blocks;
    private final Transactions transactions;
    private final ApplicationEventPublisher news;
    private final Clock clock;

    /** The visible cards of the friends, by name. A banned friend stays a friend, but isn't shown until the ban ends. */
    public List<CardInfo> friends(long me) {
        return visibleCards(friendships.friendIds(me));
    }

    /** All friends, also hidden ones: the module live needs them to know who sees whose presence. */
    public List<Long> friendIds(long me) {
        return friendships.friendIds(me);
    }

    public boolean areFriends(long a, long b) {
        return friendships.existsById(new Friendship.Key(a, b));
    }

    public boolean blockedEitherWay(long a, long b) {
        return blocks.eitherWay(a, b);
    }

    /** The accounts that this account blocked, and those that blocked it (a party may hold none of them together). */
    public Set<Long> blockedEitherWay(long accountId) {
        return new HashSet<>(blocks.blockedEitherWay(accountId));
    }

    public FriendRequests requests(long me) {
        Instant since = since();
        return new FriendRequests(
                requestInfos(requests.findByToAccountIdAndCreatedAtAfterOrderByIdDesc(me, since), FriendRequest::getFromAccountId),
                requestInfos(requests.findByFromAccountIdAndCreatedAtAfterOrderByIdDesc(me, since), FriendRequest::getToAccountId));
    }

    /**
     * The order of the checks never shows a block (lobby.md §8): a request in either direction can't exist with a block (the block
     * deleted it), and the own limits come before the block, so FRIEND_LIMIT never depends on it.
     *
     * @param nickname with tag, or null when the account id is given
     */
    public RequestAnswer request(long me, String nickname, Integer tag, Long accountId) {
        return transactions.run(() -> {
            PlayerCard other = target(me, nickname, tag, accountId);
            long otherId = other.getAccountId();
            lockBoth(me, otherId);
            if (areFriends(me, otherId)) {
                throw new ApiException(HttpStatus.CONFLICT, "FRIEND_ALREADY", "You are friends already");
            }
            Instant now = clock.instant();
            FriendRequest theirs = requests.findByFromAccountIdAndToAccountId(otherId, me).orElse(null);
            if (theirs != null && theirs.isOpen(since())) {
                checkFriendLimits(me, otherId);
                makeFriends(me, otherId, now);
                return RequestAnswer.friends(CardInfo.of(other));
            }
            FriendRequest mine = requests.findByFromAccountIdAndToAccountId(me, otherId).orElse(null);
            if (mine != null && mine.isOpen(since())) {
                return RequestAnswer.sent(info(mine, other)); // sent twice: the same request
            }
            checkOwnFriendLimit(me);
            if (requests.countByFromAccountIdAndCreatedAtAfter(me, since()) >= MAX_OUTGOING_REQUESTS) {
                throw new ApiException(HttpStatus.CONFLICT, "FRIEND_LIMIT", MAX_OUTGOING_REQUESTS + " requests are open already");
            }
            if (blocks.eitherWay(me, otherId)) {
                throw notPossible();
            }
            checkFriendLimits(me, otherId);
            if (mine == null) {
                mine = requests.save(FriendRequest.of(me, otherId, now));
            } else {
                mine.renew(now); // it had run out
            }
            PlayerCard myCard = cards.findById(me).orElseThrow(IllegalStateException::new);
            if (myCard.isVisible()) { // else the other one sees the request when my card has arrived
                news.publishEvent(new FriendNews.RequestSent(info(mine, myCard), otherId));
            }
            return RequestAnswer.sent(info(mine, other));
        });
    }

    public CardInfo accept(long me, long requestId) {
        return transactions.run(() -> {
            FriendRequest request = lockedRequest(requestId, me, true);
            long otherId = request.getFromAccountId();
            PlayerCard sender = cards.findById(otherId).filter(PlayerCard::isVisible).orElseThrow(FriendService::requestNotFound);
            if (areFriends(me, otherId)) {
                deleteRequestsBetween(me, otherId); // left over from a race: the friendship is what was asked for
            } else {
                checkFriendLimits(me, otherId);
                makeFriends(me, otherId, clock.instant());
            }
            return CardInfo.of(sender);
        });
    }

    /** By the receiver. */
    public void decline(long me, long requestId) {
        transactions.run(() -> delete(lockedRequest(requestId, me, true)));
    }

    /** By the sender. */
    public void cancel(long me, long requestId) {
        transactions.run(() -> delete(lockedRequest(requestId, me, false)));
    }

    /** Idempotent: removing someone who isn't a friend (any more) changes nothing. */
    public void remove(long me, long friendId) {
        transactions.run(() -> {
            lockBoth(me, friendId);
            if (friendships.deleteBetween(me, friendId) > 0) {
                news.publishEvent(new FriendNews.FriendsParted(me, friendId));
            }
        });
    }

    /** The blocked players, newest first; also hidden (banned) cards, the one exception of lobby.md §8, so a block can be lifted. */
    public List<CardInfo> blocks(long me) {
        List<Long> ids = blocks.findByAccountIdOrderByCreatedAtDesc(me).stream().map(Block::getBlockedAccountId)
                .collect(Collectors.toList());
        Map<Long, PlayerCard> byId = cards.findAllById(ids).stream().collect(Collectors.toMap(PlayerCard::getAccountId, c -> c));
        return ids.stream().map(byId::get).filter(c -> c != null && c.isKnown()).map(CardInfo::of).collect(Collectors.toList());
    }

    /** Idempotent. Ends the friendship and the requests in both directions (lobby.md §8). */
    public void block(long me, long otherId) {
        if (me == otherId) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "You can't block yourself");
        }
        transactions.run(() -> {
            if (!cards.findById(otherId).filter(PlayerCard::isKnown).isPresent()) {
                throw playerNotFound();
            }
            lockBoth(me, otherId);
            if (blocks.existsById(new Block.Key(me, otherId))) {
                return;
            }
            if (blocks.countByAccountId(me) >= MAX_BLOCKS) {
                throw new ApiException(HttpStatus.CONFLICT, "BLOCK_LIMIT", MAX_BLOCKS + " players are blocked already");
            }
            blocks.save(Block.of(me, otherId, clock.instant()));
            if (friendships.deleteBetween(me, otherId) > 0) {
                news.publishEvent(new FriendNews.FriendsParted(me, otherId));
            }
            deleteRequestsBetween(me, otherId);
            news.publishEvent(new FriendNews.Blocked(me, otherId));
        });
    }

    /** Idempotent. */
    public void unblock(long me, long otherId) {
        transactions.run(() -> {
            Block.Key key = new Block.Key(me, otherId);
            if (blocks.existsById(key)) {
                blocks.deleteById(key);
            }
        });
    }

    /**
     * @param query Name#0042 exactly, or the beginning of a nickname (3 or more characters)
     * @return at most 20 visible cards, without me
     */
    public List<CardInfo> search(long me, String query) {
        String text = query == null ? "" : query.trim();
        Matcher fullName = FULL_NAME.matcher(text);
        List<PlayerCard> found;
        if (fullName.matches()) {
            found = cards.findByName(fullName.group(1), Integer.parseInt(fullName.group(2)));
        } else if (text.length() >= SEARCH_MIN_LENGTH) {
            found = cards.search(LikePattern.startingWith(text), me, PageRequest.of(0, SEARCH_ROWS));
        } else {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                    "q: Name#0042, or at least " + SEARCH_MIN_LENGTH + " characters of a nickname");
        }
        return found.stream().filter(c -> c.getAccountId() != me).map(CardInfo::of).collect(Collectors.toList());
    }

    /** For admins: friends, open requests and blocks, also of hidden players (administration.md §4.5). */
    public Relations relations(long accountId) {
        Instant since = since();
        List<Relations.Relation> friendList = new ArrayList<>();
        for (Friendship f : friendships.findByAccountIdOrderByCreatedAtDesc(accountId)) {
            friendList.add(relation(f.getFriendId(), f.getCreatedAt(), null));
        }
        List<Relations.Relation> in = new ArrayList<>();
        for (FriendRequest r : requests.findByToAccountIdAndCreatedAtAfterOrderByIdDesc(accountId, since)) {
            in.add(relation(r.getFromAccountId(), r.getCreatedAt(), r.getId()));
        }
        List<Relations.Relation> out = new ArrayList<>();
        for (FriendRequest r : requests.findByFromAccountIdAndCreatedAtAfterOrderByIdDesc(accountId, since)) {
            out.add(relation(r.getToAccountId(), r.getCreatedAt(), r.getId()));
        }
        List<Relations.Relation> blocked = new ArrayList<>();
        for (Block b : blocks.findByAccountIdOrderByCreatedAtDesc(accountId)) {
            blocked.add(relation(b.getBlockedAccountId(), b.getCreatedAt(), null));
        }
        return new Relations(friendList, in, out, blocked, blocks.countByBlockedAccountId(accountId));
    }

    /** The account is deleted (identity): it leaves all friend lists, requests and blocks. Its card is hidden by ProfileChanged. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void accountDeleted(long accountId) {
        List<Long> friends = friendships.friendIds(accountId);
        if (!friends.isEmpty()) {
            friendships.deleteTowards(accountId, friends);
        }
        friendships.deleteFrom(accountId);
        for (Long friend : friends) {
            news.publishEvent(new FriendNews.FriendsParted(accountId, friend));
        }
        for (FriendRequest request : requests.findAllOf(accountId)) {
            requests.delete(request);
            news.publishEvent(new FriendNews.RequestGone(request.getId(), request.getFromAccountId(), request.getToAccountId()));
        }
        blocks.deleteAllOf(accountId);
    }

    private PlayerCard target(long me, String nickname, Integer tag, Long accountId) {
        if (accountId != null && accountId == me) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "You can't be your own friend");
        }
        if (accountId != null) {
            return cards.findById(accountId).filter(PlayerCard::isVisible).orElseThrow(FriendService::playerNotFound);
        }
        PlayerCard card = cards.findByName(nickname, tag).stream().findFirst().orElseThrow(FriendService::playerNotFound);
        if (card.getAccountId() == me) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "You can't be your own friend");
        }
        return card; // a block shows only later, as FRIEND_NOT_POSSIBLE
    }

    /**
     * Locks the cards of both players, the lower id first. An empty card is made for a player whose card hasn't arrived yet; only then,
     * because the insert of an existing row takes a shared lock, and two shared locks that both want more would be a deadlock.
     */
    private void lockBoth(long a, long b) {
        for (long id : new long[] {Math.min(a, b), Math.max(a, b)}) {
            if (!cards.lockById(id).isPresent()) {
                cards.insertIfMissing(id);
                cards.lockById(id).orElseThrow(IllegalStateException::new);
            }
        }
    }

    /**
     * The request, read again after both cards are locked: a parallel accept, decline or block may have deleted it.
     *
     * @param receiver true: me must be its receiver, false: its sender
     */
    private FriendRequest lockedRequest(long requestId, long me, boolean receiver) {
        FriendRequest request = requests.findById(requestId)
                .filter(r -> (receiver ? r.getToAccountId() : r.getFromAccountId()) == me)
                .orElseThrow(FriendService::requestNotFound);
        lockBoth(request.getFromAccountId(), request.getToAccountId());
        if (!requests.existsById(requestId) || !request.isOpen(since())) {
            throw requestNotFound();
        }
        return request;
    }

    /** My 200 friends: FRIEND_LIMIT. The other one's 200 friends: FRIEND_NOT_POSSIBLE, the same answer as for a block. */
    private void checkFriendLimits(long me, long otherId) {
        checkOwnFriendLimit(me);
        if (friendships.countByAccountId(otherId) >= MAX_FRIENDS) {
            throw notPossible();
        }
    }

    private void checkOwnFriendLimit(long me) {
        if (friendships.countByAccountId(me) >= MAX_FRIENDS) {
            throw new ApiException(HttpStatus.CONFLICT, "FRIEND_LIMIT", "You have " + MAX_FRIENDS + " friends already");
        }
    }

    private void makeFriends(long a, long b, Instant at) {
        friendships.saveAll(Arrays.asList(Friendship.between(a, b, at)));
        deleteRequestsBetween(a, b);
        news.publishEvent(new FriendNews.FriendsMade(a, b));
    }

    private void deleteRequestsBetween(long a, long b) {
        for (FriendRequest request : requests.between(a, b)) {
            delete(request);
        }
    }

    private void delete(FriendRequest request) {
        requests.delete(request);
        news.publishEvent(new FriendNews.RequestGone(request.getId(), request.getFromAccountId(), request.getToAccountId()));
    }

    private Instant since() {
        return clock.instant().minus(REQUEST_LIFETIME);
    }

    private List<FriendRequestInfo> requestInfos(List<FriendRequest> list, Function<FriendRequest, Long> other) {
        Map<Long, PlayerCard> byId = cards.findAllById(list.stream().map(other).collect(Collectors.toList())).stream()
                .collect(Collectors.toMap(PlayerCard::getAccountId, c -> c));
        List<FriendRequestInfo> result = new ArrayList<>();
        for (FriendRequest request : list) {
            PlayerCard card = byId.get(other.apply(request));
            if (card != null && card.isVisible()) {
                result.add(info(request, card));
            }
        }
        return result;
    }

    private Relations.Relation relation(long accountId, Instant at, Long requestId) {
        PlayerCard card = cards.findById(accountId).orElse(null);
        boolean known = card != null && card.isKnown();
        return new Relations.Relation(accountId, known ? card.fullName() : "", known && card.isHidden(), at, requestId);
    }

    private static FriendRequestInfo info(FriendRequest request, PlayerCard card) {
        return new FriendRequestInfo(request.getId(), CardInfo.of(card), request.getCreatedAt());
    }

    private List<CardInfo> visibleCards(Collection<Long> ids) {
        return cards.findAllById(ids).stream().filter(PlayerCard::isVisible)
                .sorted(Comparator.comparing(PlayerCard::getNickname, String.CASE_INSENSITIVE_ORDER).thenComparing(PlayerCard::getTag))
                .map(CardInfo::of).collect(Collectors.toList());
    }

    private static ApiException notPossible() {
        return new ApiException(HttpStatus.CONFLICT, "FRIEND_NOT_POSSIBLE", "A friendship with this player isn't possible");
    }

    private static ApiException playerNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PLAYER_NOT_FOUND", "There's no player with this name");
    }

    private static ApiException requestNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "FRIEND_REQUEST_NOT_FOUND", "This request isn't open (any more)");
    }
}
