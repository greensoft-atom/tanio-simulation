package io.tanio.lobby.social.application;

import io.tanio.common.data.Transactions;
import io.tanio.common.events.AccountStatus;
import io.tanio.common.events.ProfileChanged;
import io.tanio.lobby.social.domain.PlayerCard;
import io.tanio.lobby.social.domain.PlayerCardRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The copy of the public card (lobby.md §8): only from ProfileChanged (D139), which player-service also sends for a new player. */
@Service
@RequiredArgsConstructor
public class CardService {

    private final PlayerCardRepository cards;
    private final Transactions transactions;

    /**
     * A newer version replaces the copy, an older one is ignored (events may arrive late). The row is locked first, as every change of
     * a card (database.md §5): the empty row of a friend request may come at the same time, and last_seen_at must not be overwritten.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(long accountId, ProfileChanged change) {
        PlayerCard card = cards.lockById(accountId).orElse(null);
        if (card == null) {
            cards.insertIfMissing(accountId);
            card = cards.lockById(accountId).orElseThrow(IllegalStateException::new);
        }
        if (card.change(change.getNickname(), change.getTag(), change.getAvatar(), change.getLevel(), change.getVipLevel(),
                change.getStatus() != AccountStatus.ACTIVE, change.getProfileVersion())) {
            cards.save(card);
        }
    }

    /** The card others may see: empty if it hasn't arrived yet, or the player is banned or deleted. */
    public Optional<CardInfo> visible(long accountId) {
        return cards.findById(accountId).filter(PlayerCard::isVisible).map(CardInfo::of);
    }

    /** The visible cards among these accounts (a party: lobby.md §10). */
    public Map<Long, CardInfo> visible(Collection<Long> accountIds) {
        Map<Long, CardInfo> result = new HashMap<>();
        for (PlayerCard card : cards.findAllById(accountIds)) {
            if (card.isVisible()) {
                result.put(card.getAccountId(), CardInfo.of(card));
            }
        }
        return result;
    }

    /** Banned or deleted: such a player gets no lobby socket (lobby.md §2). A card that hasn't arrived yet isn't hidden. */
    public boolean isHidden(long accountId) {
        return cards.findById(accountId).filter(PlayerCard::isKnown).map(PlayerCard::isHidden).orElse(false);
    }

    /** last_seen_at is written when a socket opens and when OFFLINE starts (lobby.md §7): an inactive guild leader is found by it. */
    public void seen(Collection<Long> accountIds, Instant at) {
        transactions.run(() -> cards.seen(accountIds, at));
    }

    /** @return when the player opened a socket or went OFFLINE the last time; empty if never since step 3a */
    public Optional<Instant> lastSeen(long accountId) {
        return cards.findById(accountId).map(PlayerCard::getLastSeenAt);
    }
}
