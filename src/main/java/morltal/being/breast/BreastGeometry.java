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
    public static final float MIN_GAP = 0.12F;

    private BreastGeometry() {
    }

    /**
     * One box. {@code x, y, z} is the inner-top-front corner; the box extends {@code +x},
     * {@code +y} and {@code +z} from it. For the right breast {@code x} is negative and the
     * box extends toward {@code -x}, which the model handles with a mirrored cuboid.
     *
     * <p>{@code yawRadians} turns the breast outward around the vertical axis (cleavage).
     * {@code pitchRadians} tilts it forward/down with size so it reads as volume, not a shelf.
     */
    public record Box(float x, float y, float z, float width, float height, float depth,
                      float yawRadians, float pitchRadians) {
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

        float boxHeight = 1.8F + 1.6F * size;
        float depth = (0.8F + 2.6F * size) * (0.55F + 0.45F * depthScale);

        // Separation is the main control: far apart at -1, touching/merged at +1.
        // A small size-dependent nudge keeps tiny sizes from looking detached.
        float gap = Math.max(MIN_GAP, 0.95F - 0.85F * separation + 0.25F * (1.0F - size));
        float half = gap / 2.0F;

        // Never let a wide chest hang past the shoulder line.
        float width = Math.min(2.2F + 1.5F * size, Math.max(1.4F, 3.95F - half));

        // A fuller chest sits lower on the torso, and the height slider moves it up or down.
        // Positive height is higher, which is a smaller y.
        float top = 2.9F - 0.9F * height + 0.7F * (1.0F - size);
        float y = top + offsetY;
        float z = TORSO_FRONT - depth + offsetZ;

        float yaw = (float) Math.toRadians(1.0 + 9.0 * cleavage);
        // Slight forward pitch gives volume; kept small so it doesn't clip into the torso.
        float pitch = (float) Math.toRadians(4.0 + 10.0 * size + 2.0 * depthScale);

        // Yaw is outward: left turns left, right turns right.
        Box left = new Box(half, y, z, width, boxHeight, depth, yaw, pitch);
        Box right = new Box(-half, y, z, width, boxHeight, depth, -yaw, pitch);
        return new Pair(left, right);
    }
}
