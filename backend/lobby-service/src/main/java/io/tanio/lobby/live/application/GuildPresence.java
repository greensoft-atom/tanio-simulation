package io.tanio.lobby.live.application;

import io.tanio.lobby.guild.application.PresenceLookup;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The presence of guild members for GET /social/guild (lobby.md §7): the same objects as the presence pushes. */
@Component
@RequiredArgsConstructor
class GuildPresence implements PresenceLookup {

    private final PresenceBook presence;
    private final Clock clock;

    @Override
    public Map<Long, Object> of(Collection<Long> accountIds) {
        Instant now = clock.instant();
        Map<Long, Object> result = new HashMap<>();
        for (Long id : accountIds) {
            result.put(id, presence.of(id, now));
        }
        return result;
    }
}
