package morltal.being.skin;

/**
 * Re-lays-out the arms of a 64x64 player skin between the wide and slim skin formats.
 *
 * <p>Minecraft bakes the arm width into the texture: a wide skin's front face is four pixels
 * across, a slim skin's is three, and every face after it moves. Rendering one layout on the
 * other model samples neighbouring faces, so the arms look sheared and partly transparent.
 *
 * <p>This is the pure half of the fix — an array in, an array out, no game objects. The
 * client keeps the texture bookkeeping in {@code SkinConverter} and calls this on the client
 * tick, which also means the layout can be unit tested.
 *
 * <p><b>Which column survives.</b> The slim models trim the arm on its outer side and keep
 * the inner edge against the body: {@code right_arm} spans x -7..-4 instead of -8..-4 and
 * {@code left_arm} spans x 4..7 instead of 4..8. So the outer column is the one that goes.
 *
 * <p>On the unwrapped box, a face's u axis runs left to right as seen from outside:
 *
 * <ul>
 *   <li>front, top and bottom read along +x, so the right arm keeps its high-u columns and
 *       the left arm its low-u ones;</li>
 *   <li>the back face is seen from behind, so its u axis runs along -x and the choice is
 *       mirrored.</li>
 * </ul>
 *
 * <p>The two side faces are depth-wide (4) in both layouts and are copied whole.
 *
 * <p>This is a best-effort conversion. Mojang's own slim skins are redrawn rather than
 * cropped, and an uploaded wide skin has no slim art to recover; keeping the outer edge and
 * all side faces is what keeps a converted skin looking like itself.
 */
public final class SkinLayoutRemap {

    public static final int WIDTH = 64;
    public static final int HEIGHT = 64;

    private SkinLayoutRemap() {
    }

    /**
     * @param source 64x64 ARGB pixels, row-major
     * @param toSlim true for wide to slim, false for slim to wide
     * @return a new 64x64 ARGB array
     */
    public static int[] remap(int[] source, boolean toSlim) {
        if (source.length < WIDTH * HEIGHT) {
            throw new IllegalArgumentException(
                    "Skin must be at least " + WIDTH + "x" + HEIGHT + " pixels, got array of " + source.length);
        }
        int[] target = source.clone();
        clearArmRegions(target);
        // Right arm: base at (40,16), sleeve at (40,32).
        remapArm(source, target, 40, 16, true, toSlim);
        remapArm(source, target, 40, 32, true, toSlim);
        // Left arm: base at (32,48), sleeve at (48,48).
        remapArm(source, target, 32, 48, false, toSlim);
        remapArm(source, target, 48, 48, false, toSlim);
        return target;
    }

    private static void clearArmRegions(int[] pixels) {
        fill(pixels, 40, 16, 16, 16);
        fill(pixels, 40, 32, 16, 16);
        fill(pixels, 32, 48, 16, 16);
        fill(pixels, 48, 48, 16, 16);
    }

    private static void fill(int[] pixels, int x0, int y0, int w, int h) {
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0; x < x0 + w; x++) {
                pixels[y * WIDTH + x] = 0;
            }
        }
    }

    /**
     * Copies one arm's six faces from the source layout into the target layout.
     *
     * @param u        u origin of the arm box; the same in both layouts
     * @param v        v origin of the arm box; the same in both layouts
     * @param rightArm whether this is the right arm
     * @param toSlim   whether the target layout is slim
     */
    private static void remapArm(int[] source, int[] target, int u, int v,
                                 boolean rightArm, boolean toSlim) {
        int fromW = toSlim ? 4 : 3;
        int toW = toSlim ? 3 : 4;

        // Side faces: depth wide (4) in both layouts, so they only slide with the box width.
        // Outer face sits at u in both; inner face sits after the width-dependent faces.
        copyRect(source, target, u, v + 4, u, v + 4, 4, 12);
        copyRect(source, target, u + 4 + fromW, v + 4, u + 4 + toW, v + 4, 4, 12);

        // Front, top and bottom read along +x: the right arm keeps its high-u columns.
        boolean dropLowFront = rightArm;
        // Front and back are 12 tall; top and bottom are 4 deep.
        copyNarrow(source, target, u + 4, v + 4, u + 4, v + 4, fromW, toW, 12, dropLowFront, toSlim);
        copyNarrow(source, target, u + 4, v, u + 4, v, fromW, toW, 4, dropLowFront, toSlim);
        copyNarrow(source, target, u + 4 + fromW, v, u + 4 + toW, v, fromW, toW, 4, dropLowFront, toSlim);
        // The back face is seen from behind, so its u axis is mirrored: the other arm drops low.
        copyNarrow(source, target, u + 8 + fromW, v + 4, u + 8 + toW, v + 4, fromW, toW, 12,
                !dropLowFront, toSlim);
    }

    /**
     * Copies a face whose width changes, keeping the arm's outer edge intact.
     *
     * @param dropLow when narrowing, drop the low-u column; when widening, duplicate it
     * @param toSlim  true when the source is the 4-wide layout
     */
    private static void copyNarrow(int[] source, int[] target,
                                   int sx, int sy, int tx, int ty,
                                   int fromW, int toW, int height,
                                   boolean dropLow, boolean toSlim) {
        for (int row = 0; row < height; row++) {
            for (int col = 0; col < toW; col++) {
                int sourceCol;
                if (toSlim) {
                    sourceCol = col + (dropLow ? 1 : 0);
                } else {
                    sourceCol = dropLow ? Math.max(0, col - 1) : Math.min(fromW - 1, col);
                }
                target[(ty + row) * WIDTH + tx + col] = source[(sy + row) * WIDTH + sx + sourceCol];
            }
        }
    }

    private static void copyRect(int[] source, int[] target,
                                 int sx, int sy, int tx, int ty, int w, int h) {
        for (int row = 0; row < h; row++) {
            for (int col = 0; col < w; col++) {
                target[(ty + row) * WIDTH + tx + col] = source[(sy + row) * WIDTH + sx + col];
            }
        }
    }
}
