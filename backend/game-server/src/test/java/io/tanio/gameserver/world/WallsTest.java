package io.tanio.gameserver.world;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.data.GameData;
import io.tanio.game.data.Mode;
import io.tanio.game.data.ModeRules;
import io.tanio.game.protocol.RoomMessages;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * The walls of Maze (game-modes.md §11, D177) on the map of maze.json: 16 × 16 cells of 20 u over −160 … 160. Column 6 of rows 7
 * and 8 is a wall: x from −40 to −20, z from −20 to 20; the middle (columns 7, 8 of those rows) is open.
 */
class WallsTest {

    private static final ModeRules MAZE = GameData.load().mode(Mode.MAZE);
    private final Walls walls = Walls.of(MAZE);

    @Test
    void theCellsCountFromTheTopLeftCorner() {
        assertThat(walls.none()).isFalse();
        assertThat(Walls.of(GameData.load().mode(Mode.FFA)).none()).isTrue();
        assertThat(walls.colOf(-160)).isZero();
        assertThat(walls.colOf(-140.01)).isZero();
        assertThat(walls.colOf(159.9)).isEqualTo(15);
        assertThat(walls.rowOf(159.9)).as("the top row has the largest z").isZero();
        assertThat(walls.rowOf(-159.9)).isEqualTo(15);
        assertThat(walls.isWall(6, 7) && walls.isWall(6, 8) && walls.isWall(9, 7)).isTrue();
        assertThat(walls.isWall(7, 7) || walls.isWall(0, 0) || walls.isWall(-1, 7) || walls.isWall(16, 7)).as("outside: none").isFalse();
        assertThat(walls.minX(6)).isEqualTo(-40);
        assertThat(walls.maxZ(7)).isEqualTo(20);
    }

    @Test
    void circlesSquaresAndWaysTouchTheWallOnlyWhenTheyReachIt() {
        assertThat(walls.touchesCircle(-19, 0, 1)).as("touching isn't overlapping").isFalse();
        assertThat(walls.touchesCircle(-19.1, 0, 1)).isTrue();
        assertThat(walls.touchesCircle(-19.5, 20.9, 1)).as("near the corner (−20, 20), but 1.03 u away").isFalse();
        assertThat(walls.touchesCircle(-19.5, 20.5, 1)).as("0.71 u from the corner").isTrue();
        assertThat(walls.touchesSquare(-21.5, 0, 1.5)).isTrue();
        assertThat(walls.touchesSquare(-18, 0, 1.5)).isFalse();
        assertThat(walls.touchesSquare(-41.5, 0, 1.5)).as("its right side on the left side of the wall").isTrue();
        assertThat(walls.touchesSquare(-18.5, 0, 1.5)).as("its left side on the right side of the wall").isTrue();
        assertThat(walls.touchesSquare(-30, 21.5, 1.5)).as("on the top side").isTrue();
        assertThat(walls.touchesSquare(-30, -21.5, 1.5)).as("on the bottom side").isTrue();

        assertThat(walls.crosses(0, 0, -30, 0)).isTrue();
        assertThat(walls.crosses(-30, 0, -31, 1)).as("both ends inside").isTrue();
        assertThat(walls.crosses(-18, 0, -19.9, 0)).isFalse();
        assertThat(walls.crosses(-50, 0, -40, 0)).as("ends on the left side").isTrue();
        assertThat(walls.crosses(-10, 0, -20, 0)).as("ends on the right side").isTrue();
        assertThat(walls.crosses(-35, 20, -25, 20)).as("along the top side").isTrue();
        assertThat(walls.crosses(-35, -20, -25, -20)).as("along the bottom side").isTrue();
        assertThat(walls.crosses(-15, 25, -25, 15)).as("across the corner (−20, 20)").isTrue();
        assertThat(walls.crosses(-15, 26, -26, 21)).as("over the corner").isFalse();
        assertThat(Walls.segmentTouchesBox(0, 0, 10, 10, -5, 5, 15, 5)).as("through").isTrue();
        assertThat(Walls.segmentTouchesBox(0, 0, 10, 10, -5, 11, 15, 11)).isFalse();
        assertThat(Walls.segmentTouchesBox(0, 0, 10, 10, 5, -1, 5, -1)).as("a point outside").isFalse();
        assertThat(Walls.segmentTouchesBox(0, 0, 10, 10, 5, 5, 5, 5)).as("a point inside").isTrue();
    }

    @Test
    void anOpenCellCentreIsAlwaysOpenAndTheMessageHasTheGridOfTheFile() {
        SplittableRandom random = new SplittableRandom(3);
        for (int i = 0; i < 500; i++) {
            double[] place = walls.openCellCentre(random);
            assertThat(walls.touchesCircle(place[0], place[1], 9.9)).isFalse();
        }
        RoomMessages.Walls message = walls.message();
        assertThat(message.getCellSize()).isEqualTo(20);
        assertThat(message.getCols()).isEqualTo(16);
        assertThat(message.getRows()).isEqualTo(16);
        assertThat(message.getBits()).hasSize(32);
        for (int row = 0; row < 16; row++) {
            for (int col = 0; col < 16; col++) {
                assertThat(message.isWall(col, row)).as("cell %s, %s", col, row).isEqualTo(MAZE.getMaze().isWall(col, row));
            }
        }
    }
}
