package io.tanio.player.liveops.domain;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The gift of one day of the 7-day login calendar. Changed with an SQL file (liveops.md §5). */
@Entity
@Table(name = "daily_login_rule")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailyLoginRule {

    @Id
    private Integer day;
    /** JSON in the format of Reward. */
    @Column(columnDefinition = "json")
    private String reward;
}
