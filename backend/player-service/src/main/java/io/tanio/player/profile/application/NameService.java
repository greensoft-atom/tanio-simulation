package io.tanio.player.profile.application;

import io.tanio.common.data.Settings;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.player.profile.domain.Nickname;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.profile.domain.PlayerRepository;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.MonthDay;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The nickname and the birthday (D108): the player chooses them, an admin can replace a bad name. */
@Service
public class NameService {

    private static final int TAGS = 10_000;
    /** Two players can take the same name and tag in the same moment. Then the database refuses one, and it chooses again. */
    private static final int ATTEMPTS = 3;

    private final PlayerRepository players;
    private final ProfileService profiles;
    private final BlockedWordsCache blockedWords;
    private final Transactions transactions;
    private final Clock clock;
    private final IntSupplier changeDays;

    public NameService(PlayerRepository players, ProfileService profiles, BlockedWordsCache blockedWords, Transactions transactions,
            Settings settings, Clock clock) {
        this.players = players;
        this.profiles = profiles;
        this.blockedWords = blockedWords;
        this.transactions = transactions;
        this.clock = clock;
        this.changeDays = settings.number("nickname.change-days");
    }

    public NameInfo info(Player player) {
        return NameInfo.of(player, player.nextNicknameChange(waitingTime(), clock.instant()).orElse(null));
    }

    /** The same name again changes nothing, so a request that is repeated after a lost answer doesn't fail. */
    public NameInfo changeNickname(Long accountId, String nickname) {
        Optional<String> problem = Nickname.problem(nickname);
        if (problem.isPresent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NICKNAME_INVALID", problem.get());
        }
        if (blockedWords.get().findIn(nickname).isPresent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NICKNAME_NOT_ALLOWED", "This nickname isn't allowed. Please choose another one");
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return transactions.run(() -> rename(accountId, nickname));
            } catch (DataIntegrityViolationException e) {
                if (attempt == ATTEMPTS) {
                    throw e;
                }
            }
        }
    }

    /** For other names that players choose, such as a guild name or tag (guild.md §1): false if a blocked word is in it. */
    public boolean allowed(String text) {
        return !blockedWords.get().findIn(text).isPresent();
    }

    /** Only once (D59). The same date again changes nothing. */
    public Birthday setBirthday(Long accountId, int month, int day) {
        try {
            MonthDay.of(month, day); // 29 February is a birthday too
        } catch (DateTimeException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "There's no day " + day + " in month " + month);
        }
        return transactions.run(() -> {
            Player player = profiles.lockActive(accountId);
            if (!player.hasBirthday()) {
                player.setBirthday(month, day, clock.instant());
            } else if (player.getBirthMonth() != month || player.getBirthDay() != day) {
                throw new ApiException(HttpStatus.CONFLICT, "BIRTHDAY_ALREADY_SET", "The birthday can be set only once");
            }
            return Birthday.of(player);
        });
    }

    /** An admin replaces a bad name with Tank + 5 digits. Part of the transaction of the admin. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void resetNickname(Player player) {
        profiles.checkLocked(player);
        String nickname = Nickname.random();
        player.resetNickname(nickname, freeTag(nickname, player), clock.instant());
        players.saveAndFlush(player);
    }

    private NameInfo rename(Long accountId, String nickname) {
        Player player = profiles.lockActive(accountId);
        if (!nickname.equals(player.getNickname())) {
            Instant now = clock.instant();
            Optional<Instant> next = player.nextNicknameChange(waitingTime(), now);
            if (next.isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "NICKNAME_TOO_SOON", "The nickname can be changed again from " + next.get());
            }
            player.rename(nickname, freeTag(nickname, player), now);
            players.saveAndFlush(player); // the unique key decides here, inside the attempts above
        }
        return info(player);
    }

    /** The own tag if it's free for the new name, so the name stays easy to recognise. Otherwise a random free one. */
    private int freeTag(String nickname, Player player) {
        Set<Integer> used = new HashSet<>(players.tagsOf(nickname, player.getAccountId()));
        if (!used.contains(player.getTag())) {
            return player.getTag();
        }
        if (used.size() >= TAGS) {
            throw new ApiException(HttpStatus.CONFLICT, "NICKNAME_FULL", "Too many players have this nickname. Please choose another one");
        }
        int tag = ThreadLocalRandom.current().nextInt(TAGS);
        while (used.contains(tag)) {
            tag = (tag + 1) % TAGS;
        }
        return tag;
    }

    private Duration waitingTime() {
        return Duration.ofDays(changeDays.getAsInt());
    }
}
