package morltal.being.breast;

/**
 * The five numbers that describe a chest, plus the ranges they are clamped to.
 *
 * <p>Names follow what the panel shows, not what the geometry calls them, because the panel is
 * what people actually use:
 *
 * <ul>
 *   <li>{@code size} - bust size. {@code 0} is flat, {@code 1} is the largest the model allows.</li>
 *   <li>{@code separation} - {@code -1} spreads the breasts apart, {@code 1} brings them together.
 *       Zero is the neutral pose. Positive means closer, same as the slider reads.</li>
 *   <li>{@code height} - {@code -1} sits low on the chest, {@code 1} sits high.</li>
 *   <li>{@code depth} - how far the chest projects from the torso. {@code 0} is nearly flush.</li>
 *   <li>{@code cleavage} - outward tilt. {@code 0} is parallel boxes, {@code 1} is a strong V.</li>
 * </ul>
 *
 * <p>Every value is clamped in the canonical constructor rather than rejected. A hand-edited
 * config with {@code size: 7} becomes {@code 1} and logs nothing: the alternative is a mod that
 * refuses to start because someone typed a number wrong.
 */
public record BreastShape(double size, double separation, double height, double depth, double cleavage) {

    public static final double MIN_SIZE = 0.0;
    public static final double MAX_SIZE = 1.0;
    public static final double MIN_SEPARATION = -1.0;
    public static final double MAX_SEPARATION = 1.0;
    public static final double MIN_HEIGHT = -1.0;
    public static final double MAX_HEIGHT = 1.0;
    public static final double MIN_DEPTH = 0.0;
    public static final double MAX_DEPTH = 1.0;
    public static final double MIN_CLEAVAGE = 0.0;
    public static final double MAX_CLEAVAGE = 1.0;

    /** A chest that reads as female at Minecraft's scale without being a caricature. */
    public static final BreastShape DEFAULT = new BreastShape(0.55, 0.10, 0.0, 0.42, 0.18);

    public BreastShape {
        size = clamp(size, MIN_SIZE, MAX_SIZE);
        separation = clamp(separation, MIN_SEPARATION, MAX_SEPARATION);
        height = clamp(height, MIN_HEIGHT, MAX_HEIGHT);
        depth = clamp(depth, MIN_DEPTH, MAX_DEPTH);
        cleavage = clamp(cleavage, MIN_CLEAVAGE, MAX_CLEAVAGE);
    }

    public static BreastShape of(double size, double separation, double height, double depth,
                                 double cleavage) {
        return new BreastShape(size, separation, height, depth, cleavage);
    }

    public BreastShape withSize(double value) {
        return new BreastShape(value, separation, height, depth, cleavage);
    }

    public BreastShape withSeparation(double value) {
        return new BreastShape(size, value, height, depth, cleavage);
    }

    public BreastShape withHeight(double value) {
        return new BreastShape(size, separation, value, depth, cleavage);
    }

    public BreastShape withDepth(double value) {
        return new BreastShape(size, separation, height, value, cleavage);
    }

    public BreastShape withCleavage(double value) {
        return new BreastShape(size, separation, height, depth, value);
    }

    /** True when the chest has no volume and should not be drawn at all. */
    public boolean isFlat() {
        return size <= 0.02;
    }

    private static double clamp(double value, double min, double max) {
        if (Double.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
