package morltal.mas;

/**
 * An immutable snapshot of everything MAS is allowed to know about the world at one
 * moment.
 *
 * <p>Every field is readable client-side with no packet. That is a hard requirement: if a
 * signal needed the server, MAS would not use it, because MAS adds zero network traffic
 * by design.
 *
 * <p>Kept free of Minecraft types on purpose so the selection logic can be tested without
 * a running game.
 *
 * @param tick             game tick when sampled
 * @param dayTime          time of day, 0..23999
 * @param day              world day count
 * @param raining          rain flag
 * @param thundering       thunder flag
 * @param biome            biome id, e.g. {@code minecraft:dark_forest}
 * @param dimension        dimension id, e.g. {@code minecraft:overworld}
 * @param y                block y of the player
 * @param lightLevel       block light at the player, 0..15
 * @param horizontalSpeed  blocks per tick, horizontal only
 * @param onGround         whether the player is standing on something
 * @param inWater          whether the player is in water
 * @param situation        derived activity
 * @param healthFraction   0..1
 */
public record MasContext(
        long tick,
        long dayTime,
        long day,
        boolean raining,
        boolean thundering,
        String biome,
        String dimension,
        int y,
        int lightLevel,
        double horizontalSpeed,
        boolean onGround,
        boolean inWater,
        MasSituation situation,
        float healthFraction
) {

    public MasContext {
        if (biome == null || biome.isEmpty()) {
            throw new IllegalArgumentException("biome is required");
        }
        if (dimension == null || dimension.isEmpty()) {
            throw new IllegalArgumentException("dimension is required");
        }
        if (situation == null) {
            throw new IllegalArgumentException("situation is required");
        }
        if (lightLevel < 0 || lightLevel > 15) {
            throw new IllegalArgumentException("lightLevel out of range: " + lightLevel);
        }
        if (horizontalSpeed < 0) {
            throw new IllegalArgumentException("horizontalSpeed cannot be negative: " + horizontalSpeed);
        }
        if (healthFraction < 0f || healthFraction > 1f) {
            throw new IllegalArgumentException("healthFraction out of range: " + healthFraction);
        }
    }

    public Weather weather() {
        if (thundering) {
            return Weather.THUNDER;
        }
        return raining ? Weather.RAIN : Weather.CLEAR;
    }

    /** Night is 13000..22999 in vanilla day time. */
    public boolean isNight() {
        return dayTime >= 13000 && dayTime < 23000;
    }

    /** Convenience for condition checks: is it underground by depth alone? */
    public boolean isUnderground() {
        return y < 60;
    }

    public boolean isMoving() {
        return horizontalSpeed > 0.02;
    }
}
