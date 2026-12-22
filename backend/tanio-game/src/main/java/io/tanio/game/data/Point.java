package io.tanio.game.data;

import lombok.Value;

/** A place relative to something, in units: x to the right, z ahead (up on the screen). */
@Value
public class Point {

    double x;
    double z;
}
