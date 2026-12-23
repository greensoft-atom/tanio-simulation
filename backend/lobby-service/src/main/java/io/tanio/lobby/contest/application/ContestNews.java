package io.tanio.lobby.contest.application;

import io.tanio.common.events.SystemNewsRequested;
import io.tanio.game.data.RuleSet;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestType;
import io.tanio.lobby.contest.domain.PointsRules;
import io.tanio.lobby.contest.domain.TournamentRules;
import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The system posts of the contests (liveops.md §4, D181, D184), in English and Korean. Keys: season-S3 for the end of a season,
 * contest-<id>-end and contest-<id>-cancel; player-service shows each key once. A post is shown 14 days.
 */
final class ContestNews {

    static final String CATEGORY = "EVENT";
    static final Duration SHOWN = Duration.ofDays(14);
    private static final String[] EN_PLACES = {"1st", "2nd", "3rd"};
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);
    private static final Map<String, String> EN_MODES = modes("2 Teams", "4 Teams", "Tag", "Domination");
    private static final Map<String, String> KO_MODES = modes("2팀전", "4팀전", "태그전", "점령전");

    private ContestNews() {
    }

    /**
     * @param firstPlaces the guilds of the places 1 to 3, best first, "[TAG] Name" by place (a tournament has two of the 3rd place);
     *                    empty when nobody was placed
     */
    static SystemNewsRequested end(Contest contest, Map<String, String> name, List<Map.Entry<Integer, String>> firstPlaces,
            Instant now) {
        String key = contest.getType() == ContestType.SEASON ? "season-" + contest.getSeasonKey() : "contest-" + contest.getId() + "-end";
        StringBuilder en = new StringBuilder();
        StringBuilder ko = new StringBuilder();
        for (int i = 0; i < firstPlaces.size(); i++) {
            String sep = i == 0 ? "" : " · ";
            int place = firstPlaces.get(i).getKey();
            en.append(sep).append(EN_PLACES[place - 1]).append(' ').append(firstPlaces.get(i).getValue());
            ko.append(sep).append(place).append("위 ").append(firstPlaces.get(i).getValue());
        }
        if (firstPlaces.isEmpty()) {
            en.append("No guild was placed.");
            ko.append("순위에 든 길드가 없습니다.");
        } else {
            en.append(". The prizes are in the guild treasuries.");
            ko.append(". 상금은 길드 금고로 지급되었습니다.");
        }
        return new SystemNewsRequested(key, CATEGORY, texts(name.get("en") + ": the results", korean(name) + ": 결과"),
                texts(en.toString(), ko.toString()), false, null, now.plus(SHOWN), null);
    }

    /** The start of a points event: its window and what counts; shown until its end. */
    static SystemNewsRequested opened(Contest contest, Map<String, String> name, PointsRules rules) {
        String window = TIME.format(contest.getStartsAt()) + " – " + TIME.format(contest.getEndsAt()) + " UTC";
        String en = window + ". Guild points for " + counted(rules, "kills", "wins", "score") + " in "
                + rules.getModes().stream().map(m -> EN_MODES.getOrDefault(m, m)).collect(Collectors.joining(", ")) + ". The best "
                + rules.getTopMembers() + " members of each guild count.";
        String ko = window + ". " + rules.getModes().stream().map(m -> KO_MODES.getOrDefault(m, m)).collect(Collectors.joining(", "))
                + "에서 " + counted(rules, "처치", "승리", "점수") + "로 길드 점수를 얻습니다. 길드마다 상위 " + rules.getTopMembers()
                + "명의 점수가 합산됩니다.";
        return new SystemNewsRequested(openKey(contest), CATEGORY, texts(name.get("en"), korean(name)), texts(en, ko), false, null,
                contest.getEndsAt(), null);
    }

    /** The registration of a tournament: its size, rules and times; shown until its start. */
    /** @param memberHours how long a player of a roster must be in the guild (guild.treasury-member-hours) */
    static SystemNewsRequested registration(Contest contest, Map<String, String> name, TournamentRules rules, long memberHours) {
        int size = rules.getPlayersPerSide();
        long checkInFrom = TournamentRules.CHECK_IN_OPENS.toMinutes();
        long checkInTo = TournamentRules.SEATING.toMinutes();
        boolean kills = rules.getRuleSet() == RuleSet.KILLS;
        boolean equal = rules.getStatPolicy() == StatPolicy.EQUAL;
        String en = "A tournament of " + contest.getMaxGuilds() + " guilds, " + size + " a side, " + (kills ? "Kills" : "Domination")
                + ", " + (equal ? "equal stats" : "normal stats") + ". Leaders and vices register a roster of " + size + " to "
                + (size + TournamentRules.SUBSTITUTES) + " members (in the guild for " + memberHours + " h) from "
                + TIME.format(contest.getRegistrationOpensAt()) + " to " + TIME.format(contest.getRegistrationClosesAt())
                + " UTC, and check in " + checkInFrom + " to " + checkInTo + " minutes before the start at "
                + TIME.format(contest.getStartsAt()) + " UTC.";
        String ko = contest.getMaxGuilds() + "개 길드 토너먼트, " + size + "대" + size + ", " + (kills ? "킬전" : "점령전") + ", "
                + (equal ? "동일 능력치" : "일반 능력치") + ". 길드장과 부길드장이 " + TIME.format(contest.getRegistrationOpensAt()) + " – "
                + TIME.format(contest.getRegistrationClosesAt()) + " UTC에 " + size + "~" + (size + TournamentRules.SUBSTITUTES)
                + "명의 명단(가입 " + memberHours + "시간 이상)을 등록하고, " + TIME.format(contest.getStartsAt()) + " UTC 시작 " + checkInFrom
                + "분 전부터 " + checkInTo + "분 전까지 체크인합니다.";
        return new SystemNewsRequested(openKey(contest), CATEGORY, texts(name.get("en"), korean(name)), texts(en, ko), false, null,
                contest.getStartsAt(), null);
    }

    /** "kills, wins and score": the parts that give points. */
    private static String counted(PointsRules rules, String kills, String wins, String score) {
        List<String> parts = new ArrayList<>();
        if (rules.getPerKill() > 0) {
            parts.add(kills);
        }
        if (rules.getPerWin() > 0) {
            parts.add(wins);
        }
        if (rules.getPerThousandScore() > 0) {
            parts.add(score);
        }
        return String.join(", ", parts);
    }

    /** The cancel; the post of the start (a points event) ends with it. */
    static SystemNewsRequested cancelled(Contest contest, Map<String, String> name, Instant now) {
        return new SystemNewsRequested("contest-" + contest.getId() + "-cancel", CATEGORY, texts(name.get("en") + ": cancelled",
                korean(name) + ": 취소"), texts("This contest is cancelled. It gives no prizes.",
                "이 대회는 취소되었습니다. 상품은 지급되지 않습니다."), false, null, now.plus(SHOWN),
                Collections.singletonList(openKey(contest)));
    }

    /** A tournament with fewer than 4 guilds checked in at its seating is cancelled; the post of its registration ends. */
    static SystemNewsRequested tooFew(Contest contest, Map<String, String> name, int guilds, Instant now) {
        return new SystemNewsRequested("contest-" + contest.getId() + "-cancel", CATEGORY, texts(name.get("en") + ": cancelled",
                korean(name) + ": 취소"), texts("Only " + guilds + " guilds checked in, fewer than " + TournamentRules.MIN_GUILDS
                + ": the tournament is cancelled. It gives no prizes.", "체크인한 길드가 " + guilds + "개로 " + TournamentRules.MIN_GUILDS
                + "개보다 적어 토너먼트가 취소되었습니다. 상품은 지급되지 않습니다."), false, null, now.plus(SHOWN),
                Collections.singletonList(openKey(contest)));
    }

    private static String openKey(Contest contest) {
        return "contest-" + contest.getId() + "-open";
    }

    /** The Korean name, or the English one if the contest has none. */
    private static String korean(Map<String, String> name) {
        return name.getOrDefault("ko", name.get("en"));
    }

    private static Map<String, String> modes(String teams2, String teams4, String tag, String domination) {
        Map<String, String> names = new HashMap<>();
        names.put("TEAMS2", teams2);
        names.put("TEAMS4", teams4);
        names.put("TAG", tag);
        names.put("DOMINATION", domination);
        return names;
    }

    private static Map<String, String> texts(String en, String ko) {
        Map<String, String> texts = new HashMap<>();
        texts.put("en", en);
        texts.put("ko", ko);
        return texts;
    }
}
