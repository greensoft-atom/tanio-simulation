package io.tanio.lobby.live.application;

import io.tanio.lobby.guild.application.GuildDirectory;
import io.tanio.lobby.guild.application.GuildNews;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * The news of the module guild, pushed after the commit (lobby.md §3): guild.updated to the members (the client loads
 * GET /social/guild again) and to those who joined or left, and the notifications. {@link GuildDirectory} has read the new members
 * before (its listener comes first).
 */
@Component
@RequiredArgsConstructor
class GuildPushes {

    private final Sockets sockets;
    private final GuildDirectory directory;

    @TransactionalEventListener
    public void updated(GuildNews.Updated news) {
        Set<Long> to = new LinkedHashSet<>(directory.members(news.getGuildId()));
        to.addAll(news.getAccounts());
        sockets.push(new ArrayList<>(to), "guild.updated", Collections.singletonMap("guildId", news.getGuildId()));
    }

    @TransactionalEventListener
    public void notify(GuildNews.Notify news) {
        sockets.push(news.getTo(), "notify", new Notify(news.getKind(), news.getData()));
    }

    /** notify {kind, data}. */
    @Value
    static class Notify {
        String kind;
        Object data;
    }
}
