package io.tanio.game.data;

import lombok.Value;

/** From min to max, both included. */
@Value
public class Range {

    double min;
    double max;

    boolean isValid() {
        return min >= 0 && min <= max;
    }
}
