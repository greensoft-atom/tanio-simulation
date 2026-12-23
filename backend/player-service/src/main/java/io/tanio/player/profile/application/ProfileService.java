package io.tanio.player.profile.application;

import io.tanio.common.data.LikePattern;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.AccountStatus;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.player.profile.domain.Nickname;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.profile.domain.PlayerRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** The player row: name, level, status. All other modules may use this service; it uses none of them. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileService {

    private static final Pattern COMPLETE_NAME = Pattern.compile("(.+)#(\\d{4})");
    /** The second one is what Hibernate says after it has written the row in this transaction. The row stays locked then. */
    private static final Set<LockModeType> LOCKED = EnumSet.of(LockModeType.PESSIMISTIC_WRITE, LockModeType.OPTIMISTIC_FORCE_INCREMENT);

    private final PlayerRepository players;
    private final EntityManager entities;
    private final Clock clock;
    /** Lazy: the module that builds the card uses this service itself. */
    private final ObjectProvider<ProfileCards> cards;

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
        Player player = players.lockById(accountId).orElseThrow(ProfileService::notFound);
        watch(player, player.getProfileVersion());
        return player;
    }

    /**
     * Stops a mistake in our code: gems, exp and items may change only while the player is locked. Otherwise two requests at
     * the same moment could spend the same gems.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void checkLocked(Player player) {
        if (!entities.contains(player) || !LOCKED.contains(entities.getLockMode(player))) {
            throw new IllegalStateException("Player " + player.getAccountId() + " isn't locked. Use lockActive or lock first");
        }
    }

    public Player get(Long accountId) {
        return players.findById(accountId).orElseThrow(ProfileService::notFound);
    }

    /** A player that others may see: not deleted (D109). */
    public Player getShown(Long accountId) {
        return players.findById(accountId).filter(player -> !player.isDeleted()).orElseThrow(ProfileService::notFound);
    }

    /** @param name the beginning of the nickname, or a complete name like Tank48213#0042, or null */
    public PageResponse<PlayerInfo> search(String name, PageQuery page) {
        Matcher complete = COMPLETE_NAME.matcher(name == null ? "" : name.trim());
        boolean oneName = complete.matches();
        String nickname = oneName ? LikePattern.exactly(complete.group(1)) : LikePattern.startingWith(name);
        Integer tag = oneName ? Integer.valueOf(complete.group(2)) : null;
        return page.answer(players.search(nickname, tag, page.beforeId(), page.rows()), PlayerInfo::of, Player::getAccountId);
    }

    /** The account was banned, unbanned or deleted in identity-service. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void changeStatus(Long accountId, AccountStatus status, Instant changedAt) {
        boolean changed = lock(accountId).changeStatus(status, changedAt, clock.instant());
        log.info("Player {} is {} in identity{}", accountId, status, changed ? "" : ", but a newer change is already known");
    }

    /**
     * The player joined or left a guild in lobby (GuildMembershipChanged, D173). It raises the profile version, so the boards get the
     * guild with ProfileChanged.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void changeGuild(Long accountId, Long guildId, long version) {
        Player player = lock(accountId);
        if (!player.changeGuild(guildId, version, clock.instant())) {
            log.info("Player {}: guild {} of version {} is older than version {}; ignored", accountId, guildId, version,
                    player.getGuildVersion());
        }
    }

    /**
     * The player row with a random name like Tank48213 (D73). Part of the transaction that creates a player.
     * If the player exists already or the name is in use, the database refuses it (DataIntegrityViolationException).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void create(Long accountId) {
        Player player = players.saveAndFlush(Player.create(accountId, Nickname.random(), ThreadLocalRandom.current().nextInt(10_000),
                clock.instant()));
        watch(player, 0); // a new player sends its first card
    }

    /**
     * The one place that sends ProfileChanged (D118, D133): the version of a locked player is remembered, and just before the
     * commit the card is sent if the version rose. So no change that others see can forget it.
     */
    private void watch(Player player, long versionBefore) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Player " + player.getAccountId() + " is changed outside a transaction of Transactions");
        }
        Watch watch = null;
        for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
            if (s instanceof Watch) {
                watch = (Watch) s;
                break;
            }
        }
        if (watch == null) {
            watch = new Watch();
            TransactionSynchronizationManager.registerSynchronization(watch);
        }
        watch.players.putIfAbsent(player, versionBefore);
    }

    /**
     * The players watched in one transaction. It is kept as a synchronization of that transaction, not as a resource, because
     * Spring puts the synchronizations aside during a separate transaction inside it (Transactions.runSeparately): a player
     * created there sends its card when the separate transaction commits, also if the outer one is undone later.
     */
    private final class Watch implements TransactionSynchronization {

        private final Map<Player, Long> players = new IdentityHashMap<>();

        @Override
        public void beforeCommit(boolean readOnly) {
            for (Map.Entry<Player, Long> e : players.entrySet()) {
                if (e.getKey().getProfileVersion() > e.getValue()) {
                    cards.getObject().changed(e.getKey());
                }
            }
        }
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PLAYER_NOT_FOUND", "There's no player with this account id");
    }
}
