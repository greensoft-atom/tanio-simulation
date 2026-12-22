package io.tanio.game.data;

import lombok.Value;

/** Cube, Pyramid or IcoSphere: gamedata/shapes.json. Shapes stand still (movement-and-physics.md §6). */
@Value
public class ShapeType {

    /** The shape type of the protocol: the position in the file. */
    int index;
    String id;
    String name;
    double health;
    /** Battle exp for destroying it. */
    double exp;
    /** Side of its square hit box. */
    double size;
    /** Its share of the shapes of a room; all shares add up to 1. */
    double share;
}
