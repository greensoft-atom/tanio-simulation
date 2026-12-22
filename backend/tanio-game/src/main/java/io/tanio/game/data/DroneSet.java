package io.tanio.game.data;

import lombok.Value;

/** The drones of a drone class: how many places the ring has, and their shape (tank-classes.md §6). */
@Value
public class DroneSet {

    public enum Shape {
        TRIANGLE,
        SQUARE
    }

    /** Places on the ring; place i is at the angle i × 360° / count. At most 16, the size of the mask in the protocol. */
    int count;
    Shape shape;
}
