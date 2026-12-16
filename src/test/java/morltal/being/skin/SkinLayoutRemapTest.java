package morltal.being.skin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The remap is checked with a source where every pixel carries its own coordinates, so a
 * copy that lands one column or one row off cannot pass by accident.
 *
 * <p>The column rule is not a guess: the slim player models in the game jar trim the arm on
 * its outer side ({@code right_arm} spans x -7..-4 instead of -8..-4, {@code left_arm} 4..7
 * instead of 4..8). The front, top and bottom faces read along +x, the back face is seen
 * from behind and reads along -x, which is why the back keeps the opposite column.
 */
class SkinLayoutRemapTest {

    private static final int W = SkinLayoutRemap.WIDTH;

    /** One arm: box origin in the skin plus which way its front face reads. */
    private record Arm(int u, int v, boolean rightArm) {
    }

    private static final Arm[] ARMS = {
            new Arm(40, 16, true),   // right arm base
            new Arm(40, 32, true),   // right sleeve
            new Arm(32, 48, false),  // left arm base
            new Arm(48, 48, false),  // left sleeve
    };

    /** ARGB whose red channel is x and green channel is y. Alpha is opaque. */
    private static int mark(int x, int y) {
        return 0xFF000000 | (x << 16) | (y << 8);
    }

    private static int[] filled() {
        int[] pixels = new int[W * SkinLayoutRemap.HEIGHT];
        for (int y = 0; y < SkinLayoutRemap.HEIGHT; y++) {
            for (int x = 0; x < W; x++) {
                pixels[y * W + x] = mark(x, y);
            }
        }
        return pixels;
    }

    private static int at(int[] pixels, int x, int y) {
        return pixels[y * W + x];
    }

    private static int sourceCol(boolean toSlim, boolean dropLow, int fromW, int col) {
        return toSlim ? col + (dropLow ? 1 : 0) : (dropLow ? Math.max(0, col - 1) : Math.min(fromW - 1, col));
    }

    /**
     * Asserts a width-dependent face landed where the layout says it should, column by
     * column, against the source pixel it must have come from.
     */
    private static void assertFace(int[] source, int[] converted,
                                   int sx, int sy, int tx, int ty,
                                   int fromW, int toW, int height,
                                   boolean dropLow, boolean toSlim,
                                   String label) {
        for (int row = 0; row < height; row++) {
            for (int col = 0; col < toW; col++) {
                int expected = at(source, sx + sourceCol(toSlim, dropLow, fromW, col), sy + row);
                assertEquals(expected, at(converted, tx + col, ty + row),
                        label + " col " + col + " row " + row);
            }
        }
    }

    @Test
    void everyFaceLandsOnItsOwnColumns() {
        int[] wide = filled();
        int[] slim = SkinLayoutRemap.remap(wide, true);

        for (Arm arm : ARMS) {
            int u = arm.u();
            int v = arm.v();
            boolean right = arm.rightArm();
            String name = (right ? "right" : "left") + "@" + u + "," + v;
            boolean dropLow = right;

            // Sides: depth-wide, copied whole and only moved by the narrower box.
            for (int row = 0; row < 12; row++) {
                for (int col = 0; col < 4; col++) {
                    assertEquals(at(wide, u + col, v + 4 + row), at(slim, u + col, v + 4 + row),
                            name + " outer " + col + "," + row);
                    assertEquals(at(wide, u + 8 + col, v + 4 + row), at(slim, u + 7 + col, v + 4 + row),
                            name + " inner " + col + "," + row);
                }
            }
            // Front, top and bottom read along +x.
            assertFace(wide, slim, u + 4, v + 4, u + 4, v + 4, 4, 3, 12, dropLow, true, name + " front");
            assertFace(wide, slim, u + 4, v, u + 4, v, 4, 3, 4, dropLow, true, name + " top");
            assertFace(wide, slim, u + 8, v, u + 7, v, 4, 3, 4, dropLow, true, name + " bottom");
            // The back face reads along -x.
            assertFace(wide, slim, u + 12, v + 4, u + 11, v + 4, 4, 3, 12, !dropLow, true, name + " back");
        }
    }

    @Test
    void theOuterEdgeIsWhatSurvivesNarrowing() {
        int[] wide = filled();
        int[] slim = SkinLayoutRemap.remap(wide, true);

        // Right front columns are 44..47 in the wide layout; the outer edge is column 0.
        assertEquals(at(wide, 45, 20), at(slim, 44, 20));
        assertEquals(at(wide, 47, 20), at(slim, 46, 20));
        // Left front columns are 36..39; the outer edge is the last column and is dropped.
        assertEquals(at(wide, 36, 52), at(slim, 36, 52));
        assertEquals(at(wide, 38, 52), at(slim, 38, 52));
        assertNotEquals(at(wide, 39, 52), at(slim, 38, 52));
    }

    @Test
    void theBackFaceMirrorsTheFront() {
        int[] wide = filled();
        int[] slim = SkinLayoutRemap.remap(wide, true);

        // Right back: wide 52..55 -> slim 51..53. The back reads along -x, so the right arm
        // keeps its low-u columns 0..2 — the opposite of its front.
        for (int col = 0; col < 3; col++) {
            assertEquals(at(wide, 52 + col, 20), at(slim, 51 + col, 20), "right back col " + col);
            assertEquals(at(wide, 44 + col + 1, 52), at(slim, 43 + col, 52), "left back col " + col);
        }
    }

    @Test
    void everythingOutsideTheArmBlocksIsUntouched() {
        int[] wide = filled();
        int[] slim = SkinLayoutRemap.remap(wide, true);

        int[][] points = {{0, 0}, {8, 8}, {12, 12}, {20, 20}, {16, 30}, {4, 20}, {8, 28},
                {40, 15}, {56, 40}, {24, 56}, {63, 47}};
        for (int[] point : points) {
            assertEquals(at(wide, point[0], point[1]), at(slim, point[0], point[1]),
                    "pixel " + point[0] + "," + point[1]);
        }
    }

    @Test
    void slimLayoutHasNoHolesInTheArms() {
        int[] wide = filled();
        int[] slim = SkinLayoutRemap.remap(wide, true);

        for (Arm arm : ARMS) {
            int u = arm.u();
            int v = arm.v();
            // Every face rectangle of the slim layout: outer, front, inner, back, top, bottom.
            int[][] faces = {
                    {u, v + 4, 4, 12},
                    {u + 4, v + 4, 3, 12},
                    {u + 7, v + 4, 4, 12},
                    {u + 11, v + 4, 3, 12},
                    {u + 4, v, 3, 4},
                    {u + 7, v, 3, 4},
            };
            for (int[] face : faces) {
                for (int y = face[1]; y < face[1] + face[3]; y++) {
                    for (int x = face[0]; x < face[0] + face[2]; x++) {
                        assertNotEquals(0, at(slim, x, y), "hole at " + x + "," + y);
                    }
                }
            }
        }
    }

    @Test
    void wideningDuplicatesTheEdgeItWouldHaveDropped() {
        int[] slimSource = filled();
        int[] wide = SkinLayoutRemap.remap(slimSource, false);

        // Right front: slim 44..46 -> wide 44..47, duplicating the low-u edge.
        assertEquals(at(slimSource, 44, 20), at(wide, 44, 20));
        assertEquals(at(slimSource, 44, 20), at(wide, 45, 20));
        assertEquals(at(slimSource, 46, 20), at(wide, 47, 20));

        // Left front: slim 36..38 -> wide 36..39, duplicating the high-u edge.
        assertEquals(at(slimSource, 36, 52), at(wide, 36, 52));
        assertEquals(at(slimSource, 38, 52), at(wide, 38, 52));
        assertEquals(at(slimSource, 38, 52), at(wide, 39, 52));
    }

    @Test
    void roundTripKeepsTheColumnsThatWereNotDropped() {
        int[] wide = filled();
        int[] back = SkinLayoutRemap.remap(SkinLayoutRemap.remap(wide, true), false);

        for (int row = 0; row < 12; row++) {
            // Right front kept wide columns 1..3.
            for (int col = 1; col < 4; col++) {
                assertEquals(at(wide, 44 + col, 20 + row), at(back, 44 + col, 20 + row));
            }
            // Left front kept wide columns 0..2.
            for (int col = 0; col < 3; col++) {
                assertEquals(at(wide, 36 + col, 52 + row), at(back, 36 + col, 52 + row));
            }
            // Right back kept wide columns 0..2.
            for (int col = 0; col < 3; col++) {
                assertEquals(at(wide, 52 + col, 20 + row), at(back, 52 + col, 20 + row));
            }
            // Left back kept wide columns 1..3.
            for (int col = 1; col < 4; col++) {
                assertEquals(at(wide, 44 + col, 52 + row), at(back, 44 + col, 52 + row));
            }
        }
    }

    @Test
    void rejectsATruncatedSkinInsteadOfReadingOutOfBounds() {
        assertThrows(IllegalArgumentException.class,
                () -> SkinLayoutRemap.remap(new int[64 * 32], true));
    }
}
