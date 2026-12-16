package morltal.being.breast;

/**
 * A two-axis spring that makes the chest lag behind the body.
 *
 * <p>One axis is vertical (bounce while walking, landing after a jump), one is depth (swing
 * forward when the body stops moving). They are independent springs with the same constants,
 * which is the smallest model that looks alive without turning into a cloth simulation.
 *
 * <p>Deliberately not a rigid-body solver: there is no collision, no chain, no gravity
 * constant to tune. A chest that reacts to walking needs four numbers, and this has them.
 *
 * <p>The spring is integrated with semi-implicit Euler at whatever step the caller supplies,
 * clamped to a sane window so a stalled frame cannot launch the model into orbit. State is
 * immutable and lives per entity on the client; nothing here touches the server.
 */
public final class BreastMotion {

    /** Largest visual displacement, in model pixels. Beyond this the boxes leave the torso. */
    public static final float MAX_OFFSET = 1.2F;

    /** Largest velocity, in pixels per second. Only a guard against pathological dt. */
    public static final float MAX_SPEED = 12.0F;

    private static final float MIN_DT = 0.001F;
    private static final float MAX_DT = 0.1F;

    private BreastMotion() {
    }

    /** Displacement and velocity, in model pixels. Positive {@code offsetY} is down. */
    public record State(float offsetY, float offsetZ, float velocityY, float velocityZ) {

        public static final State REST = new State(0.0F, 0.0F, 0.0F, 0.0F);

        public boolean isResting() {
            return Math.abs(offsetY) < 0.001F && Math.abs(offsetZ) < 0.001F
                    && Math.abs(velocityY) < 0.001F && Math.abs(velocityZ) < 0.001F;
        }
    }

    /**
     * Advances one step.
     *
     * @param state      previous state, never {@code null}
     * @param drive      downward acceleration from the body's motion, roughly {@code -1..1}.
     *                   Positive pushes the chest down, which is what happens when the body
     *                   accelerates upward.
     * @param bounce     {@code 0..1}; higher means the spring is allowed to overshoot more
     * @param floppiness {@code 0..1}; higher means softer springs and slower recovery
     * @param dt         seconds since the previous step
     */
    public static State step(State state, float drive, float bounce, float floppiness, float dt) {
        if (state == null) {
            return State.REST;
        }
        float step = Math.max(MIN_DT, Math.min(MAX_DT, dt));
        float soft = clamp(floppiness, 0.0F, 1.0F);
        float springy = clamp(bounce, 0.0F, 1.0F);

        // Softer spring and less damping as floppiness rises; bounce trades damping for travel.
        float stiffness = 90.0F - 50.0F * soft;
        float damping = 2.0F * (float) Math.sqrt(stiffness) * (0.62F - 0.30F * springy);

        float accelY = -stiffness * state.offsetY() - damping * state.velocityY()
                + drive * 45.0F * (0.4F + springy);
        float accelZ = -stiffness * state.offsetZ() - damping * state.velocityZ()
                - drive * 18.0F * (0.4F + springy);

        float velocityY = clamp(state.velocityY() + accelY * step, -MAX_SPEED, MAX_SPEED);
        float velocityZ = clamp(state.velocityZ() + accelZ * step, -MAX_SPEED, MAX_SPEED);

        float offsetY = clamp(state.offsetY() + velocityY * step, -MAX_OFFSET, MAX_OFFSET);
        float offsetZ = clamp(state.offsetZ() + velocityZ * step, -MAX_OFFSET, MAX_OFFSET);

        return new State(offsetY, offsetZ, velocityY, velocityZ);
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
