package io.tanio.game.data;

import java.util.ArrayList;
import java.util.List;

/** Collects the broken rules of the game data, so that one start shows all of them and not only the first. */
final class Problems {

    private final List<String> found = new ArrayList<>();

    /** Notes the problem if the rule is broken. */
    void check(boolean rule, String file, String problem) {
        if (!rule) {
            found.add(file + ": " + problem);
        }
    }

    void throwIfAny() {
        if (!found.isEmpty()) {
            throw new GameDataException(found);
        }
    }
}
