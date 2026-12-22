package io.tanio.player.shop.application;

import io.tanio.common.data.NightlyCheck;
import io.tanio.common.data.Settings;
import io.tanio.player.shop.domain.InventoryReason;
import io.tanio.player.shop.domain.InventoryTxRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

/**
 * A few missing items are normal: a visit that starts before the results of the last one arrived can use an item once more than
 * owned (D143). Many in one day look like a player who uses this on purpose: the setting battle.missing-alert says how many.
 */
@Component
class BattleUseCheck implements NightlyCheck {

    private static final int MAX_PLAYERS = 100;

    private final InventoryTxRepository history;
    private final Clock clock;
    private final IntSupplier alert;

    BattleUseCheck(InventoryTxRepository history, Clock clock, Settings settings) {
        this.history = history;
        this.clock = clock;
        this.alert = settings.number("battle.missing-alert");
    }

    @Override
    public String name() {
        return "battle-uses";
    }

    @Override
    public List<String> problems() {
        long atLeast = Math.max(1, alert.getAsInt());
        return history.missingSince(InventoryReason.BATTLE_USE, clock.instant().minus(Duration.ofDays(1)), atLeast, PageRequest.of(0, MAX_PLAYERS))
                .stream()
                .map(s -> "player " + s.getAccountId() + ", " + s.getMissing() + " items used in battle without owning them in the last day:"
                        + " GET /admin/player/players/" + s.getAccountId() + "/battle-uses")
                .collect(Collectors.toList());
    }
}
