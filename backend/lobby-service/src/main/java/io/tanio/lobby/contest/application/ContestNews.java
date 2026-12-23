package io.tanio.lobby.contest.application;

import io.tanio.common.events.SystemNewsRequested;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestType;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The system posts of the contests (liveops.md §4, D181, D184), in English and Korean. Keys: season-S3 for the end of a season,
 * contest-<id>-end and contest-<id>-cancel; player-service shows each key once. A post is shown 14 days.
 */
final class ContestNews {

    static final String CATEGORY = "EVENT";
    static final Duration SHOWN = Duration.ofDays(14);
    private static final String[] EN_PLACES = {"1st", "2nd", "3rd"};

    private ContestNews() {
    }

    /** @param firstThree "[TAG] Name" of the first three guilds, best first; empty when nobody was placed */
    static SystemNewsRequested end(Contest contest, Map<String, String> name, List<String> firstThree, Instant now) {
        String key = contest.getType() == ContestType.SEASON ? "season-" + contest.getSeasonKey() : "contest-" + contest.getId() + "-end";
        StringBuilder en = new StringBuilder();
        StringBuilder ko = new StringBuilder();
        for (int i = 0; i < firstThree.size(); i++) {
            String sep = i == 0 ? "" : " · ";
            en.append(sep).append(EN_PLACES[i]).append(' ').append(firstThree.get(i));
            ko.append(sep).append(i + 1).append("위 ").append(firstThree.get(i));
        }
        if (firstThree.isEmpty()) {
            en.append("No guild was placed.");
            ko.append("순위에 든 길드가 없습니다.");
        } else {
            en.append(". The prizes are in the guild treasuries.");
            ko.append(". 상금은 길드 금고로 지급되었습니다.");
        }
        return new SystemNewsRequested(key, CATEGORY, texts(name.get("en") + ": the results", korean(name) + ": 결과"),
                texts(en.toString(), ko.toString()), false, null, now.plus(SHOWN));
    }

    static SystemNewsRequested cancelled(Contest contest, Map<String, String> name, Instant now) {
        return new SystemNewsRequested("contest-" + contest.getId() + "-cancel", CATEGORY, texts(name.get("en") + ": cancelled",
                korean(name) + ": 취소"), texts("This contest is cancelled. It gives no prizes.",
                "이 대회는 취소되었습니다. 상품은 지급되지 않습니다."), false, null, now.plus(SHOWN));
    }

    /** The Korean name, or the English one if the contest has none. */
    private static String korean(Map<String, String> name) {
        return name.getOrDefault("ko", name.get("en"));
    }

    private static Map<String, String> texts(String en, String ko) {
        Map<String, String> texts = new HashMap<>();
        texts.put("en", en);
        texts.put("ko", ko);
        return texts;
    }
}
