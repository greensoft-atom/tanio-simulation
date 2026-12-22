package io.tanio.lobby.game.application;

import io.tanio.common.data.Settings;
import io.tanio.game.data.Mode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;
import org.springframework.stereotype.Component;

/**
 * The switches of the game-servers as numbers in the table setting (D116): mode.(MODE).enabled for every mode, bots.enabled and
 * bots.fill-to. An admin changes them with PUT /api/v1/admin/lobby/settings/(name); every node has them within a second.
 */
@Component
public class GameSwitchSettings {

    private final Map<Mode, IntSupplier> modes = new EnumMap<>(Mode.class);
    private final IntSupplier botsEnabled;
    private final IntSupplier botsFillTo;

    public GameSwitchSettings(Settings settings) {
        for (Mode mode : Mode.values()) {
            modes.put(mode, settings.number("mode." + mode.name() + ".enabled"));
        }
        botsEnabled = settings.number("bots.enabled");
        botsFillTo = settings.number("bots.fill-to");
    }

    /** Whether players may start this mode now. Running rooms of a closed mode play on. */
    public boolean isOpen(Mode mode) {
        return modes.get(mode).getAsInt() > 0;
    }

    /** What every node should have. A fill-to above 20 counts as 20: a room has 20 seats. */
    public Switches current() {
        List<String> open = new ArrayList<>();
        for (Mode mode : Mode.values()) {
            if (isOpen(mode)) {
                open.add(mode.name());
            }
        }
        return new Switches(open, botsEnabled.getAsInt() > 0, Math.min(Switches.MAX_FILL_TO, botsFillTo.getAsInt()));
    }
}
