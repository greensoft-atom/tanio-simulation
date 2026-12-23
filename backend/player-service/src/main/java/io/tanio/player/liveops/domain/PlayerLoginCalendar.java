package io.tanio.player.liveops.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.time.LocalDate;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Where the player is in the 7-day login calendar, and on how many game days it came (liveops.md §3). */
@Entity
@Table(name = "player_login_calendar")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerLoginCalendar extends AssignedIdEntity<Long> {

    @Id
    private Long accountId;
    private Integer cycleDay;
    private LocalDate lastClaimDay;
    private Integer loginDays;
    private LocalDate lastLoginDay;

    public static PlayerLoginCalendar start(Long accountId) {
        PlayerLoginCalendar calendar = new PlayerLoginCalendar();
        calendar.accountId = accountId;
        calendar.cycleDay = 0;
        calendar.loginDays = 0;
        return calendar;
    }

    /** The day of the 7-day cycle whose gift comes next: 1–7. A missed day doesn't reset the cycle. */
    public int nextDay() {
        return cycleDay % DailyLoginTable.DAYS + 1;
    }

    /** Counts a game day on which the player came, once per day. @return true if it is a new day */
    public boolean cameOn(LocalDate day) {
        if (day.equals(lastLoginDay)) {
            return false;
        }
        lastLoginDay = day;
        loginDays++;
        return true;
    }

    /** The gift of {@link #nextDay()} was claimed on this game day. */
    public void claimed(LocalDate day) {
        cycleDay = nextDay();
        lastClaimDay = day;
    }

    @Override
    public Long getId() {
        return accountId;
    }
}
