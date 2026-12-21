package io.tanio.player.profile.application;

import io.tanio.common.data.LikePattern;
import io.tanio.common.error.ApiException;
import io.tanio.common.web.PageResponse;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.profile.domain.PlayerRepository;
import io.tanio.player.profile.domain.PlayerStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The player row: name, level, status. All other modules may use this service; it uses none of them. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileService {

    private static final Pattern COMPLETE_NAME = Pattern.compile("(.+)#(\\d{4})");

    private final PlayerRepository players;
    private final Clock clock;

    public Optional<Player> find(Long accountId) {
        return players.findById(accountId);
    }

    public boolean exists(Long accountId) {
        return players.existsById(accountId);
    }

    /**
     * Locks the player for a change that the player wants. It must be the first step of the transaction; then no other
     * request of the same player can run in between (docs/backend/database.md, section 5).
     * A banned player is refused here, also with an access token that is still valid.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Player lockActive(Long accountId) {
        Player player = lock(accountId);
        if (!player.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_BANNED", "This account is banned");
        }
        return player;
    }

    /** Locks the player for a change by an admin or by an event. It works for banned players too. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Player lock(Long accountId) {
        return players.lockById(accountId).orElseThrow(ProfileService::notFound);
    }

    public Player get(Long accountId) {
        return players.findById(accountId).orElseThrow(ProfileService::notFound);
    }

    /** @param name the beginning of the nickname, or a complete name like Tank48213#0042, or null */
    public PageResponse<PlayerInfo> search(String name, Long cursor, int limit) {
        Matcher complete = COMPLETE_NAME.matcher(name == null ? "" : name.trim());
        boolean oneName = complete.matches();
        String nickname = oneName ? LikePattern.exactly(complete.group(1)) : LikePattern.startingWith(name);
        List<PlayerInfo> rows = players.search(nickname, oneName ? Integer.valueOf(complete.group(2)) : null,
                cursor == null ? Long.MAX_VALUE : cursor, PageRequest.of(0, limit + 1)).stream()
                .map(PlayerInfo::of)
                .collect(Collectors.toList());
        return PageResponse.of(rows, limit, PlayerInfo::getAccountId);
    }

    /** The account was banned or unbanned in identity-service. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void changeStatus(Long accountId, PlayerStatus status, Instant changedAt) {
        boolean changed = lock(accountId).changeStatus(status, changedAt, clock.instant());
        log.info("Player {} is {} in identity{}", accountId, status, changed ? "" : ", but a newer change is already known");
    }

    /**
     * The player row with a random name like Tank48213 (D73). Part of the transaction that creates a player.
     * If the player exists already or the name is in use, the database refuses it (DataIntegrityViolationException).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void create(Long accountId) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String nickname = "Tank" + random.nextInt(10_000, 100_000);
        players.saveAndFlush(Player.create(accountId, nickname, random.nextInt(10_000), clock.instant()));
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PLAYER_NOT_FOUND", "There's no player with this account id");
    }
}
