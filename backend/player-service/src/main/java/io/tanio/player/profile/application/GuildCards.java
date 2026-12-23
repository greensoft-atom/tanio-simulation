package io.tanio.player.profile.application;

import io.tanio.common.events.GuildChanged;
import io.tanio.player.profile.domain.GuildCard;
import io.tanio.player.profile.domain.GuildCardRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The copy of the guilds (guild.md §9, D173): only from GuildChanged of lobby, for the profile card. */
@Service
@RequiredArgsConstructor
public class GuildCards {

    private final GuildCardRepository cards;

    /** Events of one guild come one after the other (the same sender and aggregate), so two never insert the same row. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(long guildId, GuildChanged change) {
        GuildCard card = cards.findById(guildId).orElseGet(() -> GuildCard.create(guildId));
        if (card.change(change.getName(), change.getTag(), change.getLevel(), change.getVersion())) {
            cards.save(card);
        }
    }

    /** @return empty for null, a disbanded guild, or one whose GuildChanged hasn't arrived yet */
    public Optional<GuildInfo> shown(Long guildId) {
        return guildId == null ? Optional.empty() : cards.findById(guildId).filter(GuildCard::isShown).map(GuildInfo::of);
    }
}
