package io.tanio.player.liveops.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.time.LocalDate;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Where the player is in the 7-day login calendar. */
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

    @Override
    public Long getId() {
        return accountId;
    }
}
