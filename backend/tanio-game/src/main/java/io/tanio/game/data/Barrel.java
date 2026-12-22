package io.tanio.game.data;

import lombok.Value;

/** One barrel of a class, for a tank of scale 1 that aims up (+z). Everything grows with the tank's scale. */
@Value
public class Barrel {

    /** Where the bullet starts, relative to the tank's centre: x to the right, z ahead. */
    double x;
    double z;
    /** Direction of the bullet in degrees, clockwise from the aim. */
    double angle;
    /** Bullet size: the bullet's radius is 0.5 × size × tank scale. */
    double size;
}
