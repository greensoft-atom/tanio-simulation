package io.tanio.ranking.boards.application;

import io.tanio.common.events.AccountStatus;
import io.tanio.common.events.ProfileChanged;
import io.tanio.ranking.boards.domain.PlayerCard;
import io.tanio.ranking.boards.domain.PlayerCardRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The copy of the public card (ranking.md §6). */
@Service
@RequiredArgsConstructor
public class CardService {

    private final PlayerCardRepository cards;
    private final BoardService boards;

    /**
     * A deleted account also leaves the boards for good (deleting is final, D107): so the hidden entries are only those of banned
     * players, which are few, and the ranks stay quick to count (ranking.md §5.4).
     *
     * @param at when player-service made the change
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(long accountId, ProfileChanged change, Instant at) {
        PlayerCard card = cards.findById(accountId).orElseGet(() -> PlayerCard.create(accountId));
        boolean wasDeleted = card.isDeleted();
        boolean newer = card.change(change.getNickname(), change.getTag(), change.getAvatar(), change.getLevel(), change.getVipLevel(),
                change.getGuildId(), change.getStatus() != AccountStatus.ACTIVE, change.getStatus() == AccountStatus.DELETED,
                change.getProfileVersion(), at);
        if (newer) {
            cards.save(card);
            if (card.isDeleted() && !wasDeleted) {
                boards.clear(accountId);
            }
        }
    }

    /** True if the account is deleted. An account without a card isn't: it has played, but its card hasn't arrived yet. */
    public boolean isDeleted(long accountId) {
        return cards.findById(accountId).map(PlayerCard::isDeleted).orElse(false);
    }
}
