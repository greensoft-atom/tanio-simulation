package io.tanio.player.liveops.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.Value;

/** The quests of a game day: the daily set, and the overall quests. */
@Value
public class QuestsInfo {
    LocalDate day;
    /** When the next game day begins with a new daily set; unclaimed daily rewards are gone then. */
    Instant resetsAt;
    List<QuestView> daily;
    List<QuestView> overall;
}
