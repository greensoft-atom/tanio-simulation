package io.tanio.lobby.guild.application;

import java.util.Collection;
import java.util.Map;

/**
 * What the members of a guild see of each other in GET /social/guild (lobby.md §7). The module live answers it; this module
 * can't call it directly, because live is above it (code-guide.md §3).
 */
public interface PresenceLookup {

    /** @return account → the presence object of the lobby socket (status, mode, roomId) */
    Map<Long, Object> of(Collection<Long> accountIds);
}
