package io.tanio.lobby.guild.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Seasons;
import io.tanio.common.events.MatchRecorded;
import io.tanio.lobby.guild.domain.Guild;
import io.tanio.lobby.guild.domain.GuildMatch;
import io.tanio.lobby.guild.domain.GuildMatchKind;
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
 * The result of a guild match (MatchRecorded with its guildMatchId, D165(5), D175, D179), in the transaction of the event inbox: the
 * match is FINISHED (or VOID after VOID and DRAIN) with its sides and players; a rated war gives each active guild its rating, guild
 * points, treasury income and guild exp, a paid Guild Clash the guild points, treasury income and guild exp of each side's place
 * (guild-battles.md §4, §6). Every guild point goes to the week and the season of the result's end; a rated war also writes the
 * season's rating (§5.1, D182). A result for a match that already ended changes nothing here; the players keep their personal
 * rewards from player-service.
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
    private final GuildRatings ratings;
    private final GuildPointsRepository points;
    private final GuildTreasury treasury;
    private final GuildSettings guildSettings;
    private final GuildWarSettings settings;
    private final GameDay gameDay;
    private final Seasons seasons;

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
        Map<Integer, MatchRecorded.Participant> placed = new HashMap<>(); // Guild Clash: per team, a part with the side's place
        for (MatchRecorded.Participant p : result.getParticipants()) {
            GuildMatchPlayer starter = starters.get(p.getAccountId());
            if (starter != null) { // played: it had a final life, so it came
                starter.played(p.getKills(), p.getSeconds());
                kills.merge(starter.getTeam(), p.getKills(), Integer::sum);
            }
            if (p.getPlace() != null && p.getTeamScore() != null) {
                placed.putIfAbsent(p.getTeam(), p);
            }
        }
        int winner = result.getWinner();
        boolean clash = match.getKind() == GuildMatchKind.CLASH;
        if (clash && placed.isEmpty()) {
            log.warn("Guild match {}: the result has no places (a ranking before step 4h): the winner 1st, the others 2nd", match.getId());
        }
        for (GuildMatchSide side : list) {
            if (!clash) {
                side.ended(kills.getOrDefault(side.getTeam(), 0), winner == 0 || winner == side.getTeam() ? 1 : 2);
            } else {
                MatchRecorded.Participant p = placed.get(side.getTeam());
                side.ended(p == null ? 0 : p.getTeamScore(), p != null ? p.getPlace() : placeWithoutPart(side.getTeam(), winner,
                        placed.size(), list.size()));
            }
        }
        match.finished(result.getMatchId(), reason, result.getEndedAt());
        boolean forfeit = "FORFEIT".equals(reason);
        if (clash && match.isPaid()) {
            clashRewards(match, list, starters, winner, forfeit, gameDay.of(result.getEndedAt()));
        } else if (match.getKind() == GuildMatchKind.CONTEST) {
            contestRewards(list, starters, winner, forfeit, gameDay.of(result.getEndedAt()));
        } else if (match.isRated() && list.size() == 2) {
            rewards(match, list, starters, winner, forfeit, gameDay.of(result.getEndedAt()));
        }
        guilds.matchEnded(match.getId(), guildIds);
        log.info("Guild match {} ended: {}, winner {}, kills {}", match.getId(), reason, winner, kills);
    }

    /**
     * The place of a Guild Clash side without a final life (none of its starters came): after every side that had one, as the room
     * puts it after the sides still in. From a ranking before step 4h no part has a place: the winner 1st, the others 2nd.
     */
    private static int placeWithoutPart(int team, int winner, int sidesPlaced, int sides) {
        if (sidesPlaced == 0) {
            return winner == 0 || winner == team ? 1 : 2;
        }
        return Math.min(sidesPlaced + 1, sides);
    }

    /** Both guilds locked in id order, as every guild change does; a guild that is gone gets nothing. */
    private void rewards(GuildMatch match, List<GuildMatchSide> list, Map<Long, GuildMatchPlayer> starters, int winner, boolean forfeit,
            LocalDate day) {
        Map<Long, Guild> active = lockActive(list);
        GuildMatchSide blue = list.get(0);
        GuildMatchSide red = list.get(1);
        int season = seasons.number(day);
        int ratingBlue = ratings.of(blue.getGuildId(), season); // after the locks, in the war's season
        int ratingRed = ratings.of(red.getGuildId(), season);
        int change = eloChange(ratingBlue, ratingRed, winner == 0 ? 0.5 : winner == blue.getTeam() ? 1 : 0);
        int changeBlue = change;
        int changeRed = -change;
        if (forfeit) { // the side that didn't come (or gave up) loses rating, the winner gets none (D165(5))
            changeBlue = winner == blue.getTeam() ? 0 : changeBlue;
            changeRed = winner == red.getTeam() ? 0 : changeRed;
        }
        String week = GameDay.weekKey(day);
        int wars = forfeit ? 0 : 1; // a forfeit isn't a ranked war of the week or the season (alt guilds can't farm the 10 of a season)
        for (GuildMatchSide side : list) {
            Guild guild = active.get(side.getGuildId());
            int before = side == blue ? ratingBlue : ratingRed;
            int after = Math.max(0, before + (side == blue ? changeBlue : changeRed));
            side.rated(before, after);
            if (guild == null) {
                continue;
            }
            List<GuildMatchPlayer> played = playedOf(starters, side);
            int sideKills = played.stream().mapToInt(GuildMatchPlayer::getKills).sum();
            long seconds = played.stream().mapToLong(GuildMatchPlayer::getSeconds).sum();
            boolean won = winner == side.getTeam();
            boolean lost = winner != 0 && !won;
            stats.addMatch(guild.getId(), won ? 1 : 0, sideKills, seconds);
            stats.rated(guild.getId(), after, season);
            int half = forfeit && won ? 2 : 1; // a win by forfeit pays half
            int pointsWon = lost ? (forfeit ? 0 : GuildWarSettings.POINTS_LOSS) : won ? GuildWarSettings.POINTS_WIN / half
                    : GuildWarSettings.POINTS_DRAW;
            points.add(guild.getId(), week, pointsWon, wars);
            if (season > 0) {
                points.addRated(guild.getId(), Seasons.key(season), pointsWon, wars, after);
            }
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
     * Guild Clash (guild-battles.md §6, D179), every active guild locked in id order: per side by its place 20 / 12 / 6 / 2 guild
     * points and 40 / 20 / 10 / 0 treasury blue gems per starter who played, and 2 × the guild exp (its kills, and the win for the
     * winner's starters). A side without a starter who played gets nothing but the match in its stats; after a forfeit the winner
     * gets half, the others nothing but their exp. Never a rating, and not a ranked war on the points boards.
     */
    private void clashRewards(GuildMatch match, List<GuildMatchSide> list, Map<Long, GuildMatchPlayer> starters, int winner,
            boolean forfeit, LocalDate day) {
        Map<Long, Guild> active = lockActive(list);
        String week = GameDay.weekKey(day);
        String season = seasons.key(day).orElse(null);
        for (GuildMatchSide side : list) {
            Guild guild = active.get(side.getGuildId());
            if (guild == null) {
                continue;
            }
            List<GuildMatchPlayer> played = playedOf(starters, side);
            int sideKills = played.stream().mapToInt(GuildMatchPlayer::getKills).sum();
            long seconds = played.stream().mapToLong(GuildMatchPlayer::getSeconds).sum();
            boolean won = winner == side.getTeam();
            stats.addMatch(guild.getId(), won ? 1 : 0, sideKills, seconds);
            if (!played.isEmpty()) {
                int half = forfeit && won ? 2 : 1;
                boolean byPlace = !forfeit || won;
                int pointsWon = byPlace ? GuildWarSettings.clashPoints(side.getPlace()) / half : 0;
                if (pointsWon > 0) {
                    points.add(guild.getId(), week, pointsWon, 0); // not a ranked war
                    if (season != null) {
                        points.add(guild.getId(), season, pointsWon, 0);
                    }
                }
                side.paid(byPlace ? payTreasury(guild, match, (long) GuildWarSettings.clashBlue(side.getPlace()) * played.size() / half,
                        day) : 0);
                long exp = (long) GuildWarSettings.EXP_FACTOR * ((long) sideKills * guildSettings.expPerKill()
                        + (won ? (long) played.size() * guildSettings.expPerWin() : 0)) / half;
                if (exp > 0 && guild.addExp(exp, guilds.levels::expToNext)) {
                    guilds.cardEvents.guildChanged(guild);
                }
            }
            guilds.updated(guild);
        }
    }

    /**
     * A tournament game (guild-battles.md §6, D186), both guilds locked in id order: 30 guild points for the winner (week and season;
     * by forfeit half), nothing for a draw or a loss, and 2 × the guild exp as in a war. Never a rating and no treasury: the
     * tournament pays its prizes. Not a ranked war on the points boards.
     */
    private void contestRewards(List<GuildMatchSide> list, Map<Long, GuildMatchPlayer> starters, int winner, boolean forfeit,
            LocalDate day) {
        Map<Long, Guild> active = lockActive(list);
        String week = GameDay.weekKey(day);
        String season = seasons.key(day).orElse(null);
        for (GuildMatchSide side : list) {
            Guild guild = active.get(side.getGuildId());
            if (guild == null) {
                continue;
            }
            List<GuildMatchPlayer> played = playedOf(starters, side);
            int sideKills = played.stream().mapToInt(GuildMatchPlayer::getKills).sum();
            long seconds = played.stream().mapToLong(GuildMatchPlayer::getSeconds).sum();
            boolean won = winner == side.getTeam();
            stats.addMatch(guild.getId(), won ? 1 : 0, sideKills, seconds);
            int half = forfeit && won ? 2 : 1;
            if (won) {
                points.add(guild.getId(), week, GuildWarSettings.POINTS_WIN / half, 0);
                if (season != null) {
                    points.add(guild.getId(), season, GuildWarSettings.POINTS_WIN / half, 0);
                }
            }
            long exp = (long) GuildWarSettings.EXP_FACTOR * ((long) sideKills * guildSettings.expPerKill()
                    + (won ? (long) played.size() * guildSettings.expPerWin() : 0)) / half;
            if (exp > 0 && guild.addExp(exp, guilds.levels::expToNext)) {
                guilds.cardEvents.guildChanged(guild);
            }
            guilds.updated(guild);
        }
    }

    /** The guilds of the sides, locked in id order as every guild change does; a guild that is gone is null. */
    private Map<Long, Guild> lockActive(List<GuildMatchSide> list) {
        Map<Long, Guild> active = new TreeMap<>();
        for (GuildMatchSide side : list) {
            active.put(side.getGuildId(), null);
        }
        for (Long guildId : active.keySet()) {
            active.put(guildId, guilds.guilds.lockById(guildId).filter(Guild::isActive).orElse(null));
        }
        return active;
    }

    private static List<GuildMatchPlayer> playedOf(Map<Long, GuildMatchPlayer> starters, GuildMatchSide side) {
        return starters.values().stream().filter(p -> p.getTeam() == side.getTeam() && p.isPlayed()).collect(Collectors.toList());
    }

    /**
     * Treasury blue gems of a war (guild-battles.md §6): per starter who played 40 for a win (+ 1 per kill), 10 for a loss played to
     * the end, 20 for a draw; a win by forfeit half, a loss by forfeit nothing.
     */
    private long pay(Guild guild, GuildMatch match, int played, int kills, boolean won, boolean lost, boolean forfeit, int half,
            LocalDate day) {
        if (!match.isPaid() || played == 0 || lost && forfeit) {
            return 0;
        }
        long raw = won ? (long) GuildWarSettings.BLUE_WIN * played + (long) GuildWarSettings.BLUE_PER_KILL * kills
                : (long) (lost ? GuildWarSettings.BLUE_LOSS : GuildWarSettings.BLUE_DRAW) * played;
        return payTreasury(guild, match, raw / half, day);
    }

    /**
     * With the guild level's bonus; only within the first guild-war.paid-matches paid guild matches of the guild on the game day, and
     * within its daily cap.
     */
    private long payTreasury(Guild guild, GuildMatch match, long base, LocalDate day) {
        if (base <= 0) {
            return 0;
        }
        long amount = base * (100 + guilds.levels.treasuryBonusPct(guild.getLevel())) / 100;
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
