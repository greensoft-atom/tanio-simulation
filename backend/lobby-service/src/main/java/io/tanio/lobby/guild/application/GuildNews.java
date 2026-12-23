package io.tanio.lobby.guild.application;

import java.util.List;
import lombok.Value;

/**
 * What changed in a guild. The guild services publish these Spring events inside their transaction; after the commit the
 * {@link GuildDirectory} reads the changed members again (first), then the module live pushes them. So this module knows no sockets.
 */
public final class GuildNews {

    private GuildNews() {
    }

    /**
     * Something of the guild changed: members, roles, settings, name, level, or the guild itself. Its members get guild.updated;
     * the accounts that joined, left or changed their role are read again, and get it too.
     */
    @Value
    public static class Updated {
        long guildId;
        List<Long> accounts;
    }

    /** A guild match ended (FINISHED or VOID, D175): the squads that played it can form again. */
    @Value
    public static class MatchEnded {
        long guildMatchId;
        List<Long> guildIds;
    }

    /**
     * notify {kind, data} to some players: GUILD_INVITE, GUILD_REQUEST, GUILD_ACCEPTED, GUILD_KICKED, the GUILD_CHALLENGE kinds, and
     * CONTEST_PRIZE of the contest engine (lobby.md §3).
     */
    @Value
    public static class Notify {
        List<Long> to;
        String kind;
        Object data;
    }
}
