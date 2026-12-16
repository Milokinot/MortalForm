package morltal.being.breast;

/**
 * Turns a {@link BreastShape} into two boxes in player-model pixels.
 *
 * <p>Coordinates match the vanilla player model exactly: the torso spans {@code x -4..4},
 * {@code y 0..12}, {@code z -2..2}, its front face is {@code z = -2}, and {@code +y} points
 * <em>down</em>. A box that protrudes forward therefore starts at {@code z = -2 - depth} and
 * grows back toward the torso.
 *
 * <p>This is pure arithmetic on purpose. Geometry that can be unit-tested is geometry that
 * does not need a screenshot to verify, and the in-game check becomes "does it look right"
 * instead of "is the sign wrong".
 */
public final class BreastGeometry {

    /** Torso front face, in player-model pixels. */
    public static final float TORSO_FRONT = -2.0F;

    /** Smallest gap between the two boxes, so they never z-fight at maximum cleavage. */
    public static final float MIN_GAP = 0.30F;

    private BreastGeometry() {
    }

    /**
     * One box. {@code x, y, z} is the inner-top-front corner; the box extends {@code +x},
     * {@code +y} and {@code +z} from it. For the right breast {@code x} is negative and the
     * box extends toward {@code -x}, which the model handles with a mirrored cuboid.
     */
    public record Box(float x, float y, float z, float width, float height, float depth,
                      float tiltRadians) {
    }

    /** The pair. Left is the player's left, which is {@code +x} in model space. */
    public record Pair(Box left, Box right) {
    }

    public static Pair of(BreastShape shape) {
        return of(shape, 0.0F, 0.0F);
    }

    /**
     * @param offsetY vertical physics offset in pixels, positive is down
     * @param offsetZ forward physics offset in pixels, positive is forward
     */
    public static Pair of(BreastShape shape, float offsetY, float offsetZ) {
        float size = (float) shape.size();
        float separation = (float) shape.separation();
        float height = (float) shape.height();
        float depthScale = (float) shape.depth();
        float cleavage = (float) shape.cleavage();

        float boxHeight = 1.6F + 1.2F * size;
        float depth = (0.7F + 2.3F * size) * (0.55F + 0.45F * depthScale);

        // Bigger and closer-together both shrink the gap; the floor keeps the boxes apart.
        float gap = Math.max(MIN_GAP, 0.5F + 1.4F * (1.0F - size) - 0.9F * separation);
        float half = gap / 2.0F;

        // Never let a wide chest hang past the shoulder line.
        float width = Math.min(2.0F + 1.6F * size, Math.max(1.2F, 3.9F - half));

        // A fuller chest sits lower on the torso, and the height slider moves it up or down.
        // Positive height is higher, which is a smaller y.
        float top = 3.2F - 0.8F * height + 0.9F * (1.0F - size);
        float y = top + offsetY;
        float z = TORSO_FRONT - depth + offsetZ;

        float tilt = (float) Math.toRadians(2.0 + 16.0 * cleavage);

        // Tilt is outward: the box's bottom edge moves away from the centre line.
        Box left = new Box(half, y, z, width, boxHeight, depth, -tilt);
        Box right = new Box(-half, y, z, width, boxHeight, depth, tilt);
        return new Pair(left, right);
    }
}
