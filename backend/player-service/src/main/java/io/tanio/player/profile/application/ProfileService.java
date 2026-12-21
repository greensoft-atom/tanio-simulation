package io.tanio.player.profile.application;

import io.tanio.player.profile.domain.Player;
import io.tanio.player.profile.domain.PlayerRepository;
import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The player row: name, level, status. All other modules may use this service; it uses none of them. */
@Service
@RequiredArgsConstructor
public class ProfileService {

    private final PlayerRepository players;
    private final Clock clock;

    public Optional<Player> find(Long accountId) {
        return players.findById(accountId);
    }

    public boolean exists(Long accountId) {
        return players.existsById(accountId);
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
}
