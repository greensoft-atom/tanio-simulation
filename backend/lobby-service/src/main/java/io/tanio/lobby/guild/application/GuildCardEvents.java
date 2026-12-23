package io.tanio.lobby.guild.application;

import io.tanio.common.events.GuildChanged;
import io.tanio.common.events.GuildMembershipChanged;
import io.tanio.common.events.Outbox;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.social.application.CardService;
import java.util.Collection;
import java.util.Map;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The guild on the profile card and the boards (guild.md §9, D173): GuildChanged to player-service and ranking, GuildMembershipChanged
 * to player-service, which sends the guild on to ranking in ProfileChanged. Every method runs in the caller's transaction, with the
 * guild locked; the events leave after the commit (outbox). A guild is shown from the payment of its fee: CREATING sends nothing.
 */
@Component
@RequiredArgsConstructor
class GuildCardEvents {

    static final String PLAYER = "player";
    static final String RANKING = "ranking";

    private final Outbox outbox;
    private final CardService cards;

    /** Name, tag or level changed (guild.version rose), the guild became active, or it was disbanded (no tag). */
    void guildChanged(Guild guild) {
        outbox.publish(guild.getId(), new GuildChanged(guild.getName(), guild.getTag(), guild.getLevel(), guild.getVersion()), PLAYER,
                RANKING);
    }

    /** @param guildId null: they left */
    void membershipChanged(Collection<Long> accountIds, Long guildId) {
        for (long accountId : new TreeSet<>(accountIds)) { // the lower id first (CardService.nextGuildVersion)
            outbox.publish(accountId, new GuildMembershipChanged(guildId, cards.nextGuildVersion(accountId)), PLAYER);
        }
    }

    /**
     * An admin sends a guild and its members again: the same versions, which the receivers take again (D173). The cards aren't
     * locked: every change of the membership of these members locks this guild first, which the caller holds.
     */
    void sendAgain(Guild guild, Collection<Long> members) {
        guildChanged(guild);
        Map<Long, Long> versions = cards.guildVersions(members);
        for (long accountId : new TreeSet<>(members)) {
            outbox.publish(accountId, new GuildMembershipChanged(guild.getId(), versions.getOrDefault(accountId, 0L)), PLAYER);
        }
    }

    /** An admin sends again that the player is in no guild, with its current version; the caller holds its card locked. */
    void leftAgain(long accountId, long version) {
        outbox.publish(accountId, new GuildMembershipChanged(null, version), PLAYER);
    }
}
