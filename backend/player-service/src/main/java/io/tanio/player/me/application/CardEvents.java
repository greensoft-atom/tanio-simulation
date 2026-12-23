package io.tanio.player.me.application;

import io.tanio.common.events.Outbox;
import io.tanio.common.events.ProfileChanged;
import io.tanio.player.profile.application.ProfileCards;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.shop.application.LoadoutService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** ProfileChanged for ranking (ranking.md §6) and lobby (lobby.md §8): name, tag, avatar, level, VIP level, status, version, guild. */
@Component
@RequiredArgsConstructor
class CardEvents implements ProfileCards {

    static final String RANKING = "ranking";
    static final String LOBBY = "lobby";

    private final LoadoutService loadouts;
    private final Outbox outbox;

    @Override
    public void changed(Player player) {
        ProfileChanged card = new ProfileChanged(player.getNickname(), player.getTag(), loadouts.lookCodes(player).getAvatar(),
                player.getLevel(), player.getVipLevel(), player.getStatus(), player.getProfileVersion(), player.getGuildId());
        outbox.publish(player.getAccountId(), card, RANKING, LOBBY);
    }
}
