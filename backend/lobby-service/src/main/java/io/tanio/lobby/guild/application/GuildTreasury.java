package io.tanio.lobby.guild.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Transactions;
import io.tanio.common.error.ApiException;
import io.tanio.common.events.GuildPayoutIssued;
import io.tanio.common.events.MatchRecorded;
import io.tanio.common.events.Outbox;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildDailyRepository;
import io.tanio.lobby.guild.domain.GuildMember;
import io.tanio.lobby.guild.domain.GuildPayout;
import io.tanio.lobby.guild.domain.GuildPayoutDailyRepository;
import io.tanio.lobby.guild.domain.GuildPayoutRepository;
import io.tanio.lobby.guild.domain.GuildStatsRepository;
import io.tanio.lobby.guild.domain.GuildTreasuryTx;
import io.tanio.lobby.guild.domain.GuildTreasuryTxRepository;
import io.tanio.lobby.guild.domain.TreasuryReason;
import io.tanio.lobby.social.application.CatalogService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The treasury of a guild (guild.md §3, D164, D172): income from won matches, payouts by the leader, corrections by an admin, and
 * the write-off when a guild ends. Every change locks the guild row first and writes a row of the ledger (guild_treasury_tx), so the
 * balance is always the balance after of its newest ledger row; the nightly check compares them.
 */
@Service
@RequiredArgsConstructor
public class GuildTreasury {

    public static final int MAX_ALLOCATIONS = 50;
    static final String PLAYER = "player";

    private final Guilds guilds;
    private final GuildSettings settings;
    private final GuildTreasuryTxRepository ledger;
    private final GuildPayoutRepository payouts;
    private final GuildDailyRepository daily;
    private final GuildPayoutDailyRepository payoutDaily;
    private final GuildStatsRepository stats;
    private final CatalogService catalog;
    private final Outbox outbox;
    private final GameDay gameDay;
    private final Transactions transactions;

    // ---------------------------------------------------------------- income

    /**
     * A counted match ended (MatchRecorded, ranking.md §11). Each guild with a qualified member counts the match in its stats. A guild
     * earns if at least guild.treasury-min-members of its members won, qualified and members for guild.treasury-member-hours, and
     * none of its members was on a losing team: (per member × those members + per kill × their kills) × (100 + the level's bonus) /
     * 100, at most what is left of the guild's daily cap. The membership is the one of now; who left the guild since doesn't count.
     * Part of the transaction of the event inbox, so a match pays once.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void matchRecorded(MatchRecorded match) {
        Map<Long, MatchRecorded.Participant> byAccount = match.getParticipants().stream()
                .collect(Collectors.toMap(MatchRecorded.Participant::getAccountId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        if (byAccount.isEmpty()) {
            return;
        }
        for (Long guildId : guilds.members.guildIdsOf(byAccount.keySet())) { // in id order: two matches lock guilds in the same order
            Guild guild = guilds.guilds.lockById(guildId).filter(Guild::isActive).orElse(null);
            if (guild != null) {
                List<GuildMember> members = guilds.members.findByGuildIdAndAccountIdIn(guildId, byAccount.keySet()); // after the lock
                matchOf(guild, match, members, byAccount);
            }
        }
    }

    private void matchOf(Guild guild, MatchRecorded match, List<GuildMember> members, Map<Long, MatchRecorded.Participant> byAccount) {
        List<MatchRecorded.Participant> qualified = new ArrayList<>();
        boolean lost = false;
        for (GuildMember m : members) {
            MatchRecorded.Participant p = byAccount.get(m.getAccountId());
            lost |= Boolean.FALSE.equals(p.getWon());
            if (p.isQualified()) {
                qualified.add(p);
            }
        }
        if (qualified.isEmpty()) {
            return;
        }
        boolean won = !lost && qualified.stream().anyMatch(p -> Boolean.TRUE.equals(p.getWon()));
        stats.addMatch(guild.getId(), won ? 1 : 0, qualified.stream().mapToLong(MatchRecorded.Participant::getKills).sum(),
                qualified.stream().mapToLong(MatchRecorded.Participant::getSeconds).sum());
        if (!won) {
            return;
        }
        Instant joinedBy = match.getEndedAt().minus(settings.treasuryMemberTime());
        Set<Long> longEnough = members.stream().filter(m -> !m.getJoinedAt().isAfter(joinedBy)).map(GuildMember::getAccountId)
                .collect(Collectors.toSet());
        List<MatchRecorded.Participant> earners = qualified.stream()
                .filter(p -> Boolean.TRUE.equals(p.getWon()) && longEnough.contains(p.getAccountId())).collect(Collectors.toList());
        if (earners.size() < settings.treasuryMinMembers()) {
            return;
        }
        long raw = (long) settings.treasuryBluePerMember() * earners.size()
                + (long) settings.treasuryBluePerKill() * earners.stream().mapToLong(MatchRecorded.Participant::getKills).sum();
        long amount = raw * (100 + guilds.levels.treasuryBonusPct(guild.getLevel())) / 100;
        LocalDate day = gameDay.of(match.getEndedAt());
        long left = Math.max(0, settings.treasuryDailyCap() - daily.incomeOn(guild.getId(), day).orElse(0L));
        long paid = Math.min(amount, left);
        String ref = match.getMatchId().toString();
        if (paid <= 0 || ledger.existsByGuildIdAndReasonAndRefId(guild.getId(), TreasuryReason.MATCH, ref)) {
            return;
        }
        book(guild, paid, TreasuryReason.MATCH, ref);
        daily.addIncome(guild.getId(), day, paid);
        guilds.updated(guild);
    }

    /**
     * The income of a guild match (guild-battles.md §6, D175): at most what is left of the guild's daily cap, which it shares with the
     * team income. Under the lock of the guild row, in the transaction of the result; once per guild match. The caller publishes the
     * change of the guild.
     *
     * @return the blue gems paid
     */
    long guildMatchIncome(Guild guild, long amount, LocalDate day, long guildMatchId) {
        long left = Math.max(0, settings.treasuryDailyCap() - daily.incomeOn(guild.getId(), day).orElse(0L));
        long paid = Math.min(amount, left);
        String ref = Long.toString(guildMatchId);
        if (paid <= 0 || ledger.existsByGuildIdAndReasonAndRefId(guild.getId(), TreasuryReason.GUILD_MATCH, ref)) {
            return 0;
        }
        book(guild, paid, TreasuryReason.GUILD_MATCH, ref);
        daily.addIncome(guild.getId(), day, paid);
        return paid;
    }

    // ---------------------------------------------------------------- payouts

    /**
     * The leader pays members from the treasury (guild.md §3): each a member for guild.treasury-member-hours, each at most what is left
     * of its daily limit from all guilds, together at most the treasury. One transaction: all or nothing. Each payout is an event to
     * player-service, which books the gems once per payout id.
     */
    public PayoutAnswer distribute(long me, List<Allocation> allocations, Integer phraseId) {
        Set<Long> distinct = new HashSet<>();
        for (Allocation a : allocations) {
            if (!distinct.add(a.getAccountId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "allocations: player " + a.getAccountId() + " twice");
            }
        }
        if (phraseId != null && !catalog.hasPhrase(phraseId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "phraseId: no such phrase in the catalog");
        }
        List<Allocation> sorted = new ArrayList<>(allocations);
        sorted.sort(Comparator.comparingLong(Allocation::getAccountId)); // the rows of the daily limits, always in the same order
        return transactions.run(() -> {
            Guilds.Mine mine = guilds.lockMine(me);
            Guilds.checkLeader(mine.getMember());
            Guild guild = mine.getGuild();
            long total = sorted.stream().mapToLong(Allocation::getAmount).sum();
            if (total > guild.getTreasuryBlue()) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_TREASURY_TOO_LOW", "The treasury has " + guild.getTreasuryBlue()
                        + " blue gems, not " + total);
            }
            Instant now = guilds.now();
            checkMembers(guild, sorted, now.minus(settings.treasuryMemberTime()));
            LocalDate day = gameDay.of(now);
            for (Allocation a : sorted) {
                payoutDaily.ensure(a.getAccountId(), day);
                if (payoutDaily.add(a.getAccountId(), day, a.getAmount(), settings.payoutDailyCap()) == 0) {
                    long left = settings.payoutDailyCap() - payoutDaily.blueOn(a.getAccountId(), day).orElse(0L);
                    throw new ApiException(HttpStatus.CONFLICT, "GUILD_PAYOUT_DAILY_CAP", "Player " + a.getAccountId() + " can get "
                            + Math.max(0, left) + " more blue gems from guilds today");
                }
            }
            List<PayoutAnswer.Payout> done = new ArrayList<>();
            for (Allocation a : sorted) {
                GuildPayout payout = payouts.save(GuildPayout.of(guild.getId(), a.getAccountId(), a.getAmount(), me, phraseId, now));
                book(guild, -a.getAmount(), TreasuryReason.PAYOUT, payout.getId().toString());
                outbox.publish(a.getAccountId(), new GuildPayoutIssued(payout.getId(), guild.getId(), a.getAmount(), phraseId), PLAYER);
                done.add(new PayoutAnswer.Payout(payout.getId(), a.getAccountId(), a.getAmount()));
            }
            guilds.updated(guild);
            return new PayoutAnswer(guild.getTreasuryBlue(), done);
        });
    }

    private void checkMembers(Guild guild, List<Allocation> allocations, Instant joinedBy) {
        Map<Long, GuildMember> members = guilds.members.findByGuildIdAndAccountIdIn(guild.getId(),
                allocations.stream().map(Allocation::getAccountId).collect(Collectors.toList())).stream()
                .collect(Collectors.toMap(GuildMember::getAccountId, Function.identity()));
        for (Allocation a : allocations) {
            GuildMember m = members.get(a.getAccountId());
            if (m == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "GUILD_MEMBER_NOT_FOUND", "Player " + a.getAccountId()
                        + " isn't in your guild");
            }
            if (!guilds.cards.visible(a.getAccountId()).isPresent()) { // banned, or deleted and the lobby doesn't know yet
                throw new ApiException(HttpStatus.NOT_FOUND, "PLAYER_NOT_FOUND", "Player " + a.getAccountId() + " can't get gems now");
            }
            if (m.getJoinedAt().isAfter(joinedBy)) {
                throw new ApiException(HttpStatus.CONFLICT, "GUILD_PAYOUT_TOO_EARLY", "Player " + a.getAccountId()
                        + " joined less than " + settings.treasuryMemberTime().toHours() + " hours ago");
            }
        }
    }

    // ---------------------------------------------------------------- reading

    /** For every member of the guild. */
    public TreasuryInfo mine(long me, PageQuery page) {
        return transactions.run(() -> {
            long guildId = guilds.members.guildIdOf(me).orElseThrow(Guilds::none);
            Guild guild = guilds.guilds.findById(guildId).filter(Guild::isActive).orElseThrow(Guilds::none);
            return info(guild, page, false);
        });
    }

    /** For an admin: also of a disbanded guild. */
    public TreasuryInfo of(long guildId, PageQuery page) {
        return transactions.run(() -> info(guilds.guilds.findById(guildId).orElseThrow(Guilds::guildNotFound), page, true));
    }

    /** @param admin with the audit id of a correction; members see only that it was an admin */
    private TreasuryInfo info(Guild guild, PageQuery page, boolean admin) {
        List<GuildTreasuryTx> rows = ledger.findByGuildIdAndIdLessThanOrderByIdDesc(guild.getId(), page.beforeId(), page.rows());
        List<Long> payoutIds = rows.stream().filter(t -> t.getReason() == TreasuryReason.PAYOUT).map(t -> Long.parseLong(t.getRefId()))
                .collect(Collectors.toList());
        Map<Long, GuildPayout> paid = payouts.findAllById(payoutIds).stream()
                .collect(Collectors.toMap(GuildPayout::getId, Function.identity()));
        PageResponse<TreasuryInfo.Entry> history = page.answer(rows, t -> TreasuryInfo.Entry.of(t,
                t.getReason() == TreasuryReason.PAYOUT ? paid.get(Long.parseLong(t.getRefId())) : null, admin), GuildTreasuryTx::getId);
        return new TreasuryInfo(guild.getId(), guild.getTreasuryBlue(), daily.incomeOn(guild.getId(), gameDay.today()).orElse(0L),
                settings.treasuryDailyCap(), history);
    }

    // ---------------------------------------------------------------- admins and the end of a guild

    /**
     * An admin corrects the treasury (administration.md §4.5); never below 0. Inside the admin's transaction, after the audit row,
     * whose id is the reference.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void correct(long guildId, long amount, long auditId) {
        Guild guild = guilds.lockActive(guildId);
        if (guild.getTreasuryBlue() + amount < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "GUILD_TREASURY_TOO_LOW", "The treasury has " + guild.getTreasuryBlue()
                    + " blue gems; it can't go below 0");
        }
        book(guild, amount, TreasuryReason.ADMIN, Long.toString(auditId));
        guilds.updated(guild);
    }

    /**
     * A contest prize (guild-battles.md §5, D184): outside the daily cap, once per contest (ledger reason CONTEST, ref the contest
     * id). In the caller's transaction; locks the guild.
     *
     * @return false if the guild is gone: it gets nothing
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean contestPrize(long guildId, long amount, long contestId) {
        Guild guild = guilds.guilds.lockById(guildId).filter(Guild::isActive).orElse(null);
        if (guild == null) {
            return false;
        }
        String ref = Long.toString(contestId);
        if (amount > 0 && !ledger.existsByGuildIdAndReasonAndRefId(guildId, TreasuryReason.CONTEST, ref)) {
            book(guild, amount, TreasuryReason.CONTEST, ref);
            guilds.updated(guild);
        }
        return true;
    }

    /** The balance of an active guild, locked: the first step of a correction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public long lockBalance(long guildId) {
        return guilds.lockActive(guildId).getTreasuryBlue();
    }

    /**
     * A guild ends by an admin or a deleted account (guild.md §3): what is left goes, with a row in the ledger. Inside the caller's
     * transaction, the guild locked.
     */
    void writeOff(Guild guild) {
        if (guild.getTreasuryBlue() > 0) {
            book(guild, -guild.getTreasuryBlue(), TreasuryReason.DISBAND, "-");
        }
    }

    /** The guild is locked; the caller publishes guilds.updated once. */
    private void book(Guild guild, long delta, TreasuryReason reason, String refId) {
        guild.changeTreasury(delta);
        guilds.guilds.saveAndFlush(guild);
        ledger.save(GuildTreasuryTx.of(guild, delta, reason, refId, guilds.now()));
    }
}
