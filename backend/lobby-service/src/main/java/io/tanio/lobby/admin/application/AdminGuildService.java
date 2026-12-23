package io.tanio.lobby.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.lobby.guild.application.ChallengeInfo;
import io.tanio.lobby.guild.application.GuildAdminInfo;
import io.tanio.lobby.guild.application.GuildChallenges;
import io.tanio.lobby.guild.application.GuildMatchInfo;
import io.tanio.lobby.guild.application.GuildMatches;
import io.tanio.lobby.guild.application.GuildService;
import io.tanio.lobby.guild.application.GuildTreasury;
import io.tanio.lobby.guild.application.TreasuryInfo;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;

/**
 * Admin endpoints of the guilds (administration.md §4.5, step 3e): search, details, rename, a new leader, disband, the treasury, the
 * cards.
 */
@Service
@RequiredArgsConstructor
public class AdminGuildService {

    private static final int PAGE = 200;

    private final GuildService guilds;
    private final GuildTreasury treasury;
    private final AdminAudit audit;
    private final GuildMatches guildMatches;
    private final GuildChallenges challenges;
    private final Transactions transactions;

    public List<GuildAdminInfo> search(String query) {
        return guilds.adminSearch(query);
    }

    public GuildAdminInfo details(long guildId) {
        return guilds.adminDetails(guildId);
    }

    /** @param name null: unchanged @param tag null: unchanged */
    public GuildAdminInfo rename(AdminCall by, long guildId, String name, String tag) {
        transactions.run(() -> {
            GuildAdminInfo before = guilds.adminRename(guildId, name, tag);
            audit.write(by, "GUILD_RENAME", "GUILD", guildId, "name", before.getName(), "tag", before.getTag(), "newName", name,
                    "newTag", tag);
        });
        return guilds.adminDetails(guildId);
    }

    public GuildAdminInfo leader(AdminCall by, long guildId, long accountId) {
        transactions.run(() -> {
            guilds.adminLeader(guildId, accountId);
            audit.write(by, "GUILD_LEADER", "GUILD", guildId, "accountId", accountId);
        });
        return guilds.adminDetails(guildId);
    }

    /** The treasury and its ledger, newest first; also of a disbanded guild. */
    public TreasuryInfo treasury(long guildId, PageQuery page) {
        return treasury.of(guildId, page);
    }

    /** Gives or takes blue gems of an active guild's treasury; never below 0. The audit id is the reference in the ledger. */
    public TreasuryInfo correctTreasury(AdminCall by, long guildId, long amount) {
        transactions.run(() -> {
            long before = treasury.lockBalance(guildId);
            long auditId = audit.write(by, "GUILD_TREASURY", "GUILD", guildId, "amount", amount, "before", before);
            treasury.correct(guildId, amount, auditId);
        });
        return treasury.of(guildId, new PageQuery());
    }

    /**
     * Sends the guilds to player-service and ranking again (D173): every active and disbanded guild, the members of the active ones,
     * and with leavers every player who left a guild since step 4f (one page of players per transaction). Once after the deploy of
     * step 4f, and when copies are wrong: a lost event, a rollback of the lobby, a restored database. Harmless: the receivers take
     * the same versions again. One transaction per guild.
     */
    public CardsSent sendCards(AdminCall by, boolean leavers) {
        transactions.run(() -> audit.write(by, "GUILD_CARDS", "GUILD", "all", "leavers", leavers));
        int guildCount = 0;
        long memberCount = 0;
        long afterId = 0;
        for (List<Long> ids = guilds.cardIdsAfter(afterId, PAGE); !ids.isEmpty(); ids = guilds.cardIdsAfter(afterId, PAGE)) {
            for (long id : ids) {
                int members = transactions.run(() -> guilds.adminSendCards(id));
                guildCount++;
                memberCount += Math.max(0, members);
                afterId = id;
            }
        }
        long leaverCount = 0;
        if (leavers) {
            Long after = 0L;
            while (after != null) {
                long from = after;
                GuildService.LeaversSent page = transactions.run(() -> guilds.adminSendLeavers(from, PAGE));
                leaverCount += page.getSent();
                after = page.getLastAccountId();
            }
        }
        return new CardsSent(guildCount, memberCount, leaverCount);
    }

    /** The answer of {@link #sendCards}: guilds (active and disbanded), members of the active ones, players in no active guild. */
    @Value
    public static class CardsSent {
        int guilds;
        long members;
        long leavers;
    }

    // ---------------------------------------------------------------- guild war (D175)

    /** The guild matches of a guild, newest first. */
    public PageResponse<GuildMatchInfo> matches(long guildId, PageQuery page) {
        return guildMatches.ofGuild(guildId, page);
    }

    public GuildMatchInfo match(long guildMatchId) {
        return guildMatches.details(guildMatchId);
    }

    /** Ends an open guild match as VOID, without rewards: a room that hangs, a match played by mistake. */
    public GuildMatchInfo voidMatch(AdminCall by, long guildMatchId) {
        return transactions.run(() -> {
            GuildMatchInfo after = guildMatches.voidByAdmin(guildMatchId);
            audit.write(by, "GUILD_MATCH_VOID", "GUILD_MATCH", guildMatchId, "guilds", after.getSides().stream()
                    .map(side -> side.getGuild().getGuildId()).collect(Collectors.toList()));
            return after;
        });
    }

    /** The 50 newest challenges that the guild sent or got. */
    public List<ChallengeInfo> challenges(long guildId) {
        return challenges.ofGuild(guildId);
    }

    /** @return the guild after it; a guild that waited for its fee is removed, then the answer shows it as it was */
    public GuildAdminInfo disband(AdminCall by, long guildId) {
        GuildAdminInfo before = guilds.adminDetails(guildId);
        boolean removed = transactions.run(() -> {
            boolean gone = guilds.adminDisband(guildId);
            audit.write(by, "GUILD_DISBAND", "GUILD", guildId, "removed", gone, "status", before.getStatus());
            return gone;
        });
        return removed ? before : guilds.adminDetails(guildId);
    }
}
