package io.tanio.lobby.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.web.PageQuery;
import io.tanio.lobby.guild.application.GuildAdminInfo;
import io.tanio.lobby.guild.application.GuildService;
import io.tanio.lobby.guild.application.GuildTreasury;
import io.tanio.lobby.guild.application.TreasuryInfo;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Admin endpoints of the guilds (administration.md §4.5, step 3e): search, details, rename, a new leader, disband. */
@Service
@RequiredArgsConstructor
public class AdminGuildService {

    private final GuildService guilds;
    private final GuildTreasury treasury;
    private final AdminAudit audit;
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
