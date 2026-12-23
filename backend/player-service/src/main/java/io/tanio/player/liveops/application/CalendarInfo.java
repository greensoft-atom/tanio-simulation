package io.tanio.player.liveops.application;

import io.tanio.common.gamedata.Reward;
import java.util.List;
import lombok.Value;

/** The 7-day login calendar as the player sees it: the gifts with its VIP bonus, and the day whose gift comes next. */
@Value
public class CalendarInfo {
    /** 1–7. */
    int nextDay;
    boolean claimedToday;
    List<Reward> days;
    int loginDays;
}
