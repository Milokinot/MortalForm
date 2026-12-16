package morltal.mas.seed;

import morltal.mas.MasContext;

/**
 * The location-dependent facts a {@link LocationWhen} is allowed to test.
 *
 * <p>Kept separate from {@link MasContext} because some of these facts exist outside a
 * world — the title screen has no player, no biome and no tick clock, but it is still a
 * place where music may or may not be allowed.
 *
 * @param inWorld    whether a world and player are loaded
 * @param screenOpen whether any screen is open (title screen, inventory, pause, chest)
 * @param worldTicks ticks since the current world was entered; 0 outside a world
 * @param ctx        world snapshot; {@code null} exactly when {@code inWorld} is false
 */
public record LocationState(boolean inWorld, boolean screenOpen, long worldTicks, MasContext ctx) {

    public LocationState {
        if (worldTicks < 0) {
            throw new IllegalArgumentException("worldTicks cannot be negative: " + worldTicks);
        }
        if (inWorld && ctx == null) {
            throw new IllegalArgumentException("an in-world location needs a context");
        }
        if (!inWorld && ctx != null) {
            throw new IllegalArgumentException("a context is only meaningful inside a world");
        }
    }

    public static LocationState outOfWorld(boolean screenOpen) {
        return new LocationState(false, screenOpen, 0L, null);
    }

    public static LocationState inWorld(MasContext ctx, boolean screenOpen, long worldTicks) {
        if (ctx == null) {
            throw new IllegalArgumentException("ctx is required");
        }
        return new LocationState(true, screenOpen, worldTicks, ctx);
    }
}
