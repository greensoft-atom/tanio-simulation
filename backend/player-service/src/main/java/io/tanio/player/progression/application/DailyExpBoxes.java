package io.tanio.player.progression.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Settings;
import io.tanio.common.error.ApiException;
import io.tanio.player.profile.domain.Player;
import io.tanio.player.progression.domain.PlayerDaily;
import io.tanio.player.progression.domain.PlayerDailyRepository;
import java.util.function.IntSupplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** How many exp boxes a player may buy on one game day: the setting exp-box.daily-limit (D77). */
@Service
public class DailyExpBoxes {

    private final PlayerDailyRepository days;
    private final GameDay gameDay;
    private final IntSupplier limit;

    public DailyExpBoxes(PlayerDailyRepository days, GameDay gameDay, Settings settings) {
        this.days = days;
        this.gameDay = gameDay;
        this.limit = settings.number("exp-box.daily-limit");
    }

    /** @return null = no limit */
    public Integer leftToday(Player player) {
        int perDay = limit.getAsInt();
        return perDay == 0 ? null : Math.max(0, perDay - today(player).getExpBoxes());
    }

    /**
     * Counts the boxes, also without a limit: so a limit that an admin switches on works for the same day.
     *
     * @param player locked by the caller
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void buy(Player player, int count) {
        Integer left = leftToday(player);
        if (left != null && count > left) {
            throw new ApiException(HttpStatus.CONFLICT, "SHOP_DAILY_LIMIT", "Only " + limit.getAsInt() + " exp boxes per day. Left today: " + left);
        }
        PlayerDaily today = today(player);
        today.addExpBoxes(count);
        days.save(today);
    }

    private PlayerDaily today(Player player) {
        PlayerDaily.Key key = new PlayerDaily.Key(player.getAccountId(), gameDay.today());
        return days.findById(key).orElseGet(() -> PlayerDaily.start(key.getAccountId(), key.getGameDay()));
    }
}
