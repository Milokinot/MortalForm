package morltal.being.uv;

/**
 * A rectangle of pixels in a 64x64 skin atlas, half-open on the far edge.
 *
 * <p>Same convention as every other rectangle in Minecraft's skin code: {@code x1, y1} is the
 * top-left pixel, {@code x2, y2} is one past the last one. That makes {@link #width()} a
 * subtraction instead of an off-by-one, which is the bug this comment exists to prevent.
 *
 * <p>Quads are what a UV map is made of: they say "this face of this box reads from these
 * pixels of the skin". Moving a quad is how a pack moves a texture; none of the geometry
 * changes.
 */
public record UvQuad(int x1, int y1, int x2, int y2) {

    /** The 64x64 skin atlas every quad is measured in. */
    public static final int ATLAS = 64;

    public UvQuad {
        if (x1 < 0 || y1 < 0 || x2 > ATLAS || y2 > ATLAS) {
            throw new IllegalArgumentException("UV quad outside the " + ATLAS + "x" + ATLAS
                    + " atlas: " + x1 + "," + y1 + " to " + x2 + "," + y2);
        }
        if (x2 <= x1 || y2 <= y1) {
            throw new IllegalArgumentException("UV quad must have a positive size: "
                    + x1 + "," + y1 + " to " + x2 + "," + y2);
        }
    }

    public static UvQuad of(int x1, int y1, int x2, int y2) {
        return new UvQuad(x1, y1, x2, y2);
    }

    public int width() {
        return x2 - x1;
    }

    public int height() {
        return y2 - y1;
    }

    public boolean sameSizeAs(UvQuad other) {
        return width() == other.width() && height() == other.height();
    }

    /** Source pixel for a target column, nearest neighbour, clamped inside the quad. */
    public int sourceX(int column, int targetWidth) {
        if (targetWidth <= 1) {
            return x1;
        }
        int offset = (int) ((long) column * width() / targetWidth);
        return x1 + Math.min(width() - 1, Math.max(0, offset));
    }

    /** Source pixel for a target row, nearest neighbour, clamped inside the quad. */
    public int sourceY(int row, int targetHeight) {
        if (targetHeight <= 1) {
            return y1;
        }
        int offset = (int) ((long) row * height() / targetHeight);
        return y1 + Math.min(height() - 1, Math.max(0, offset));
    }

    @Override
    public String toString() {
        return "UvQuad[" + x1 + "," + y1 + " " + width() + "x" + height() + "]";
    }
}
