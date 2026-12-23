package io.tanio.player.liveops.application;

import java.util.List;
import lombok.Value;

/** GET /me/rewards: the open boxes, newest first, and the login calendar. */
@Value
public class RewardsInfo {
    List<BoxInfo> boxes;
    CalendarInfo calendar;
}
