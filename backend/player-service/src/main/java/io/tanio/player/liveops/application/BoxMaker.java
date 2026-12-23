package io.tanio.player.liveops.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Json;
import io.tanio.common.data.Settings;
import io.tanio.common.gamedata.Reward;
import io.tanio.player.liveops.domain.BoxSource;
import io.tanio.player.liveops.domain.DailyLoginTable;
import io.tanio.player.liveops.domain.PlayerLoginCalendar;
import io.tanio.player.liveops.domain.RewardBox;
import io.tanio.player.liveops.domain.RewardBoxRepository;
import io.tanio.player.liveops.domain.RewardCampaign;
import io.tanio.player.liveops.domain.RewardCampaignRepository;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.wallet.application.WalletService;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes the boxes that a player may get now (D159): today's daily login gift, the birthday gift, one per running campaign. It runs
 * when the player looks at its boxes, so no job goes over all accounts; the unique key (account, source, ref) and the player lock
 * make each box once.
 */
@Component
class BoxMaker {

    /** A new account can't set its birthday to today and take the gift at once. */
    static final Duration BIRTHDAY_ACCOUNT_AGE = Duration.ofDays(30);
    /** The birthday and the 6 days after it. */
    static final int BIRTHDAY_DAYS = 7;

    private final RewardBoxRepository boxes;
    private final RewardCampaignRepository campaigns;
    private final LoginCalendarService calendars;
    private final DailyLoginTableCache dailyTable;
    private final WalletService wallets;
    private final GameDay gameDay;
    private final Json json;
    private final IntSupplier birthdayBlue;

    BoxMaker(RewardBoxRepository boxes, RewardCampaignRepository campaigns, LoginCalendarService calendars, DailyLoginTableCache dailyTable,
            WalletService wallets, GameDay gameDay, Json json, Settings settings) {
        this.boxes = boxes;
        this.campaigns = campaigns;
        this.calendars = calendars;
        this.dailyTable = dailyTable;
        this.wallets = wallets;
        this.gameDay = gameDay;
        this.json = json;
        this.birthdayBlue = settings.number(BirthdayGiftCheck.NAME);
    }

    /** @param player locked by the caller */
    @Transactional(propagation = Propagation.MANDATORY)
    void makeDue(Player player, Instant now) {
        LocalDate today = gameDay.of(now);
        dailyLogin(player, today, now);
        birthday(player, today, now);
        campaigns(player, now);
    }

    /** The calendar as the player sees it now, with its VIP bonus. */
    CalendarInfo calendar(Player player, Instant now) {
        PlayerLoginCalendar calendar = calendars.of(player.getAccountId());
        int vipPct = wallets.vipDailyRewardPct(player);
        List<Reward> days = dailyTable.get().all().stream().map(reward -> reward.withMoreGems(vipPct)).collect(Collectors.toList());
        return new CalendarInfo(calendar.nextDay(), gameDay.of(now).equals(calendar.getLastClaimDay()), days, calendar.getLoginDays());
    }

    /** The daily gift of this game day was claimed: the cycle goes on. */
    @Transactional(propagation = Propagation.MANDATORY)
    void dailyClaimed(Player player, LocalDate day) {
        calendars.of(player.getAccountId()).claimed(day);
    }

    /** One box per game day, open until the day ends. Making it counts the day as a login day (the quest objective LOGIN_DAYS). */
    private void dailyLogin(Player player, LocalDate today, Instant now) {
        PlayerLoginCalendar calendar = calendars.of(player.getAccountId());
        calendar.cameOn(today);
        String ref = today.toString();
        if (boxes.existsByAccountIdAndSourceAndSourceRef(player.getAccountId(), BoxSource.DAILY_LOGIN, ref)) {
            return;
        }
        DailyLoginTable table = dailyTable.get();
        Reward reward = table.reward(calendar.nextDay()).withMoreGems(wallets.vipDailyRewardPct(player));
        boxes.save(RewardBox.of(player.getAccountId(), BoxSource.DAILY_LOGIN, ref, json.write(reward.toJson()), gameDay.start(today.plusDays(1)), now));
    }

    /** From the birthday through 6 days after it, once per year; 29 February is 28 February in other years. */
    private void birthday(Player player, LocalDate today, Instant now) {
        int blue = birthdayBlue.getAsInt();
        if (blue <= 0 || !player.hasBirthday() || player.getCreatedAt().isAfter(now.minus(BIRTHDAY_ACCOUNT_AGE))) {
            return;
        }
        LocalDate day = birthdayFor(player.getBirthMonth(), player.getBirthDay(), today);
        if (day == null) {
            return;
        }
        String ref = Integer.toString(day.getYear());
        if (!boxes.existsByAccountIdAndSourceAndSourceRef(player.getAccountId(), BoxSource.BIRTHDAY, ref)) {
            boxes.save(RewardBox.of(player.getAccountId(), BoxSource.BIRTHDAY, ref, json.write(Reward.gems(blue, 0).toJson()),
                    gameDay.start(day.plusDays(BIRTHDAY_DAYS)), now));
        }
    }

    /**
     * The birthday whose 7 days hold this game day: this year's, or early in January last year's. 29 February is 28 February in a
     * year without it.
     *
     * @return null if today isn't in such a window
     */
    static LocalDate birthdayFor(int month, int dayOfMonth, LocalDate today) {
        MonthDay birthday = MonthDay.of(month, dayOfMonth);
        for (int year = today.getYear(); year >= today.getYear() - 1; year--) {
            LocalDate day = birthday.atYear(year);
            if (!today.isBefore(day) && today.isBefore(day.plusDays(BIRTHDAY_DAYS))) {
                return day;
            }
        }
        return null;
    }

    private void campaigns(Player player, Instant now) {
        List<RewardCampaign> running = campaigns.running(now).stream()
                .filter(campaign -> campaign.isFor(player.getLevel(), player.getCreatedAt()))
                .collect(Collectors.toList());
        if (running.isEmpty()) {
            return;
        }
        Set<String> refs = running.stream().map(campaign -> campaign.getId().toString()).collect(Collectors.toSet());
        Set<String> made = new HashSet<>(boxes.refsOf(player.getAccountId(), BoxSource.CAMPAIGN, refs));
        for (RewardCampaign campaign : running) {
            String ref = campaign.getId().toString();
            if (!made.contains(ref)) {
                boxes.save(RewardBox.of(player.getAccountId(), BoxSource.CAMPAIGN, ref, campaign.getReward(), campaign.getEndsAt(), now));
            }
        }
    }
}
