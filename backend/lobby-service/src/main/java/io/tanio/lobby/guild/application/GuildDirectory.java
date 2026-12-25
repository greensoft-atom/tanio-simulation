package io.tanio.lobby.guild.application;

import io.tanio.common.data.Transactions;
import io.tanio.lobby.guild.domain.GuildMemberRepository;
import io.tanio.lobby.guild.domain.GuildMemberRepository.ActiveMember;
import io.tanio.lobby.guild.domain.GuildRole;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * The members of the active guilds in memory, with role and tag (D154): the guild channel, broadcasts, party invites, joining a
 * guild mate and the ticket ask here, without a query. The lobby runs as one instance (D137), so this is the whole truth.
 *
 * <p>Loaded at the start and every 10 minutes; after each commit that changed a guild, the changed members are read again from the
 * database (if that fails, again every 5 s). A refresh reads and writes under one lock, so a late refresh can never put back an older
 * state: whoever reads last read the newest commit. The retry reads outside the lock (a database that is down must not hold up
 * the chat and the squads) and keeps only what no newer read of the same account replaced meanwhile.
 * It runs before the pushes of the same commit ({@link Order}), so a kicked member loses the guild channel at once.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GuildDirectory {

    private final GuildMemberRepository members;
    private final Transactions transactions;

    private final Map<Long, Entry> byAccount = new HashMap<>();
    private final Map<Long, Set<Long>> byGuild = new HashMap<>();
    /**
     * Accounts whose refresh failed, with the number of that read: they have no guild until {@link #retry} reads them again, within
     * seconds.
     */
    private final Map<Long, Long> unread = new HashMap<>();
    /** Counts the reads (load, refresh), so the retry sees whether a newer read of an account came while it read. */
    private long reads;

    /** At the start, and every 10 minutes, to be sure. */
    @PostConstruct
    synchronized void load() {
        List<ActiveMember> rows = transactions.run(members::allActive);
        reads++;
        byAccount.clear();
        byGuild.clear();
        unread.clear();
        rows.forEach(this::put);
        log.debug("Guilds: {} members of {} guilds in memory", rows.size(), byGuild.size());
    }

    @Scheduled(fixedDelay = 600_000, initialDelay = 600_000)
    void reload() {
        try {
            load();
        } catch (RuntimeException e) {
            log.warn("Guild members not read again: {}", e.toString());
        }
    }

    /** Every 5 s: the accounts of a refresh that failed, so a short database error costs their guild seconds, not 10 minutes. */
    @Scheduled(fixedDelay = 5_000, initialDelay = 5_000)
    void retry() {
        Map<Long, Long> todo;
        synchronized (this) {
            if (unread.isEmpty()) {
                return;
            }
            todo = new HashMap<>(unread);
        }
        List<ActiveMember> rows;
        try {
            rows = members.activeOf(todo.keySet());
        } catch (RuntimeException e) {
            log.warn("Guild members of {} accounts not read again: {}", todo.size(), e.toString());
            return;
        }
        synchronized (this) {
            Set<Long> still = new HashSet<>();
            todo.forEach((id, read) -> {
                if (read.equals(unread.get(id))) { // no load or refresh of it since: this read is the newest
                    still.add(id);
                }
            });
            unread.keySet().removeAll(still);
            still.forEach(this::remove);
            rows.stream().filter(row -> still.contains(row.getAccountId())).forEach(this::put);
        }
    }

    @Order(Ordered.HIGHEST_PRECEDENCE)
    @TransactionalEventListener
    public void changed(GuildNews.Updated news) {
        refresh(news.getGuildId(), news.getAccounts());
    }

    /** Reads the members of the guild and the given accounts again. */
    public synchronized void refresh(long guildId, Collection<Long> accounts) {
        Set<Long> ids = new HashSet<>(accounts);
        ids.addAll(byGuild.getOrDefault(guildId, Collections.emptySet())); // a new tag, a disbanded guild
        readAgain(ids);
    }

    private void readAgain(Set<Long> ids) {
        long read = ++reads;
        List<ActiveMember> rows;
        try {
            rows = ids.isEmpty() ? Collections.emptyList() : members.activeOf(ids);
        } catch (RuntimeException e) {
            ids.forEach(this::remove); // rather no guild for a few seconds than the rights of a kicked member
            ids.forEach(id -> unread.put(id, read));
            throw e;
        }
        ids.forEach(this::remove);
        unread.keySet().removeAll(ids);
        rows.forEach(this::put);
    }

    /** @return the guild of the account, or null */
    public synchronized Membership of(long accountId) {
        Entry entry = byAccount.get(accountId);
        return entry == null ? null : new Membership(entry.guildId, entry.role, entry.tag, entry.joinedAt);
    }

    /** The other members of the account's guild; empty without a guild. */
    public synchronized List<Long> mates(long accountId) {
        Entry entry = byAccount.get(accountId);
        if (entry == null) {
            return Collections.emptyList();
        }
        List<Long> others = new ArrayList<>(byGuild.get(entry.guildId));
        others.remove(Long.valueOf(accountId));
        return others;
    }

    public synchronized List<Long> members(long guildId) {
        return new ArrayList<>(byGuild.getOrDefault(guildId, Collections.emptySet()));
    }

    public synchronized boolean sameGuild(long a, long b) {
        Entry ea = byAccount.get(a);
        Entry eb = byAccount.get(b);
        return ea != null && eb != null && ea.guildId == eb.guildId;
    }

    /** For tests and the admin status. */
    public synchronized int size() {
        return byAccount.size();
    }

    private void put(ActiveMember row) {
        byAccount.put(row.getAccountId(), new Entry(row.getGuildId(), row.getRole(), row.getTag(), row.getJoinedAt()));
        byGuild.computeIfAbsent(row.getGuildId(), k -> new HashSet<>()).add(row.getAccountId());
    }

    private void remove(long accountId) {
        Entry entry = byAccount.remove(accountId);
        if (entry != null) {
            Set<Long> set = byGuild.get(entry.guildId);
            if (set != null && set.remove(accountId) && set.isEmpty()) {
                byGuild.remove(entry.guildId);
            }
        }
    }

    /** A player's guild as the lobby knows it now. */
    @Value
    public static class Membership {
        long guildId;
        GuildRole role;
        String tag;
        Instant joinedAt;

        /** A member at least this long may play guild matches (D165). */
        public boolean memberFor(Duration time, Instant now) {
            return !joinedAt.plus(time).isAfter(now);
        }
    }

    @Value
    private static class Entry {
        long guildId;
        GuildRole role;
        String tag;
        Instant joinedAt;
    }
}
