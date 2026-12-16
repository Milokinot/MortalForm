package morltal.being.uv;

/**
 * The six faces of a box, named the way the model names them rather than the way the
 * viewer sees them.
 *
 * <p>{@link #EAST} is the model's {@code +x}, which is the <em>player's left</em>. That
 * inversion is the single most common way to get a chest texture backwards, so the names
 * follow the coordinate system, not the mirror.
 */
public enum UvFace {
    DOWN(0, -1, 0),
    UP(0, 1, 0),
    WEST(-1, 0, 0),
    EAST(1, 0, 0),
    NORTH(0, 0, -1),
    SOUTH(0, 0, 1);

    private final float dx;
    private final float dy;
    private final float dz;

    UvFace(float dx, float dy, float dz) {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
    }

    /** Maps a model-space direction onto a face. Anything diagonal falls back to the dominant axis. */
    public static UvFace ofDirection(float x, float y, float z) {
        float ax = Math.abs(x);
        float ay = Math.abs(y);
        float az = Math.abs(z);
        if (ay >= ax && ay >= az) {
            return y >= 0 ? UP : DOWN;
        }
        if (ax >= az) {
            return x >= 0 ? EAST : WEST;
        }
        return z >= 0 ? SOUTH : NORTH;
    }

    public float x() {
        return dx;
    }

    public float y() {
        return dy;
    }

    public float z() {
        return dz;
    }
}
