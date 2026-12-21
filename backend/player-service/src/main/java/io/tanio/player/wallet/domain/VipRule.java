package io.tanio.player.wallet.domain;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One VIP level: how many points it needs and what it gives. */
@Entity
@Table(name = "vip_rule")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class VipRule {

    @Id
    private Integer vipLevel;
    private Long minPoints;
    private Integer dailyRewardPct;
    private Integer statBonusPct;
    private Integer extraDailyQuests;
    private String badge;
}
