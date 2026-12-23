package io.tanio.lobby.guild.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.events.MatchRecorded;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildMatch;
import io.tanio.lobby.guild.domain.GuildMatchPlayer;
import io.tanio.lobby.guild.domain.GuildMatchPlayerRepository;
import io.tanio.lobby.guild.domain.GuildMatchRepository;
import io.tanio.lobby.guild.domain.GuildMatchSide;
import io.tanio.lobby.guild.domain.GuildMatchSideRepository;
import io.tanio.lobby.guild.domain.GuildPointsRepository;
import io.tanio.lobby.guild.domain.GuildStatsRepository;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The result of a guild match (MatchRecorded with its guildMatchId, D165(5), D175), in the transaction of the event inbox: the match
 * is FINISHED (or VOID after VOID and DRAIN) with its sides and players, and a rated war gives each active guild its rating, guild
 * points, treasury income and guild exp (guild-battles.md §4, §6). A result for a match that already ended changes nothing here;
 * the players keep their personal rewards from player-service.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GuildWarResults {

    private final Guilds guilds;
    private final GuildMatchRepository matches;
    private final GuildMatchSideRepository sides;
    private final GuildMatchPlayerRepository players;
    private final GuildStatsRepository stats;
    private final GuildPointsRepository points;
    private final GuildTreasury treasury;
    private final GuildSettings guildSettings;
    private final GuildWarSettings settings;
    private final GameDay gameDay;

    @Transactional(propagation = Propagation.MANDATORY)
    public void recorded(MatchRecorded result) {
        GuildMatch match = matches.lockById(result.getGuildMatchId()).orElse(null);
        if (match == null) {
            log.warn("Result of match {}: the lobby has no guild match {}", result.getMatchId(), result.getGuildMatchId());
            return;
        }
        if (!match.getStatus().isOpen()) {
            log.info("Result of guild match {} came after its end ({}, {}): only personal rewards", match.getId(), match.getStatus(),
                    match.getEndReason());
            return;
        }
        List<GuildMatchSide> list = sides.findByGuildMatchIdOrderByTeam(match.getId());
        List<Long> guildIds = list.stream().map(GuildMatchSide::getGuildId).collect(Collectors.toList());
        String reason = result.getEndReason();
        if ("VOID".equals(reason) || "DRAIN".equals(reason)) {
            match.voided(result.getMatchId(), reason, result.getEndedAt());
            guilds.matchEnded(match.getId(), guildIds);
            log.info("Guild match {} is VOID ({})", match.getId(), reason);
            return;
        }
        Map<Long, GuildMatchPlayer> starters = players.findByGuildMatchIdOrderByTeamAscAccountIdAsc(match.getId()).stream()
                .collect(Collectors.toMap(GuildMatchPlayer::getAccountId, Function.identity()));
        Map<Integer, Integer> kills = new HashMap<>();
        for (MatchRecorded.Participant p : result.getParticipants()) {
            GuildMatchPlayer starter = starters.get(p.getAccountId());
            if (starter != null) { // played: it had a final life, so it came
                starter.played(p.getKills(), p.getSeconds());
                kills.merge(starter.getTeam(), p.getKills(), Integer::sum);
            }
        }
        int winner = result.getWinner();
        for (GuildMatchSide side : list) {
            side.ended(kills.getOrDefault(side.getTeam(), 0), winner == 0 || winner == side.getTeam() ? 1 : 2);
        }
        match.finished(result.getMatchId(), reason, result.getEndedAt());
        if (match.isRated() && list.size() == 2) {
            rewards(match, list, starters, winner, "FORFEIT".equals(reason), gameDay.of(result.getEndedAt()));
        }
        guilds.matchEnded(match.getId(), guildIds);
        log.info("Guild match {} ended: {}, winner {}, kills {}", match.getId(), reason, winner, kills);
    }

    /** Both guilds locked in id order, as every guild change does; a guild that is gone gets nothing. */
    private void rewards(GuildMatch match, List<GuildMatchSide> list, Map<Long, GuildMatchPlayer> starters, int winner, boolean forfeit,
            LocalDate day) {
        Map<Long, Guild> active = new TreeMap<>();
        for (GuildMatchSide side : list) {
            active.put(side.getGuildId(), null);
        }
        for (Long guildId : active.keySet()) {
            active.put(guildId, guilds.guilds.lockById(guildId).filter(Guild::isActive).orElse(null));
        }
        GuildMatchSide blue = list.get(0);
        GuildMatchSide red = list.get(1);
        int ratingBlue = stats.ratingOf(blue.getGuildId()).orElse(GuildWarSettings.START_RATING); // after the locks
        int ratingRed = stats.ratingOf(red.getGuildId()).orElse(GuildWarSettings.START_RATING);
        int change = eloChange(ratingBlue, ratingRed, winner == 0 ? 0.5 : winner == blue.getTeam() ? 1 : 0);
        int changeBlue = change;
        int changeRed = -change;
        if (forfeit) { // the side that didn't come (or gave up) loses rating, the winner gets none (D165(5))
            changeBlue = winner == blue.getTeam() ? 0 : changeBlue;
            changeRed = winner == red.getTeam() ? 0 : changeRed;
        }
        String week = GameDay.weekKey(day);
        for (GuildMatchSide side : list) {
            Guild guild = active.get(side.getGuildId());
            int before = side == blue ? ratingBlue : ratingRed;
            int after = Math.max(0, before + (side == blue ? changeBlue : changeRed));
            side.rated(before, after);
            if (guild == null) {
                continue;
            }
            List<GuildMatchPlayer> played = starters.values().stream().filter(p -> p.getTeam() == side.getTeam() && p.isPlayed())
                    .collect(Collectors.toList());
            int sideKills = played.stream().mapToInt(GuildMatchPlayer::getKills).sum();
            long seconds = played.stream().mapToLong(GuildMatchPlayer::getSeconds).sum();
            boolean won = winner == side.getTeam();
            boolean lost = winner != 0 && !won;
            stats.addMatch(guild.getId(), won ? 1 : 0, sideKills, seconds);
            stats.rated(guild.getId(), after);
            int half = forfeit && won ? 2 : 1; // a win by forfeit pays half
            int pointsWon = lost ? (forfeit ? 0 : GuildWarSettings.POINTS_LOSS) : won ? GuildWarSettings.POINTS_WIN / half
                    : GuildWarSettings.POINTS_DRAW;
            points.add(guild.getId(), week, pointsWon);
            side.paid(pay(guild, match, played.size(), sideKills, won, lost, forfeit, half, day));
            long exp = (long) GuildWarSettings.EXP_FACTOR * ((long) sideKills * guildSettings.expPerKill()
                    + (won ? (long) played.size() * guildSettings.expPerWin() : 0)) / half;
            if (exp > 0 && guild.addExp(exp, guilds.levels::expToNext)) {
                guilds.cardEvents.guildChanged(guild);
            }
            guilds.updated(guild);
        }
    }

    /**
     * Treasury blue gems (guild-battles.md §6): per starter who played 40 for a win (+ 1 per kill), 10 for a loss played to the end,
     * 20 for a draw; a win by forfeit half, a loss by forfeit nothing; with the guild level's bonus; only within the first
     * guild-war.paid-matches paid guild matches of the guild on the game day, and within its daily cap.
     */
    private long pay(Guild guild, GuildMatch match, int played, int kills, boolean won, boolean lost, boolean forfeit, int half,
            LocalDate day) {
        if (!match.isPaid() || played == 0 || lost && forfeit) {
            return 0;
        }
        long raw = won ? (long) GuildWarSettings.BLUE_WIN * played + (long) GuildWarSettings.BLUE_PER_KILL * kills
                : (long) (lost ? GuildWarSettings.BLUE_LOSS : GuildWarSettings.BLUE_DRAW) * played;
        long amount = raw / half * (100 + guilds.levels.treasuryBonusPct(guild.getLevel())) / 100;
        if (matches.paidOf(guild.getId(), gameDay.start(day), gameDay.start(day.plusDays(1))) >= settings.paidMatches()) {
            return 0;
        }
        return treasury.guildMatchIncome(guild, amount, day, match.getId());
    }

    /**
     * Elo with K 32: what the first guild gets (the other loses as much).
     *
     * @param score 1 a win of the first, 0 a loss, 0.5 a draw
     */
    static int eloChange(int first, int second, double score) {
        double expected = 1 / (1 + Math.pow(10, (second - first) / 400.0));
        return (int) Math.round(GuildWarSettings.K * (score - expected));
    }
}
