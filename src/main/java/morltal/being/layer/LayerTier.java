package morltal.being.layer;

import java.util.Collection;

/**
 * Texture resolution tiers.
 *
 * <p>Every tier is a power of two, by design. That makes a set of tiers a bitmask, so
 * "can this client render 64x?" is one integer test instead of a string comparison or
 * a directory probe. {@link #OFF} is the zero element and carries no bit.
 *
 * <p>{@code X16} is vanilla skin density and the reference every layer must read
 * correctly at. {@code X32} is the project baseline and the default shipping target.
 */
public enum LayerTier {
    OFF(0),
    X2(2),
    X4(4),
    X8(8),
    X16(16),
    X32(32),
    X64(64),
    X128(128);

    private static final LayerTier[] ASCENDING = {X2, X4, X8, X16, X32, X64, X128};

    private final int resolution;

    LayerTier(int resolution) {
        this.resolution = resolution;
    }

    /** Pixel density of this tier. {@code OFF} reports {@code 0}. */
    public int resolution() {
        return resolution;
    }

    public boolean isOff() {
        return this == OFF;
    }

    /**
     * Single-bit mask value for this tier, or {@code 0} for {@link #OFF}.
     * {@code X2 == 1}, {@code X4 == 2}, {@code X8 == 4}, and so on.
     */
    public int bit() {
        return this == OFF ? 0 : 1 << (ordinal() - 1);
    }

    /** Tiers in ascending resolution, excluding {@link #OFF}. */
    public static LayerTier[] ascending() {
        return ASCENDING.clone();
    }

    /**
     * @throws IllegalArgumentException if {@code resolution} is not a supported tier
     */
    public static LayerTier ofResolution(int resolution) {
        for (LayerTier tier : ASCENDING) {
            if (tier.resolution == resolution) {
                return tier;
            }
        }
        throw new IllegalArgumentException("Not a supported layer tier: " + resolution
                + " (expected one of 2, 4, 8, 16, 32, 64, 128)");
    }

    /** Like {@link #ofResolution} but maps {@code 0} to {@link #OFF}. */
    public static LayerTier ofResolutionOrOff(int resolution) {
        return resolution == 0 ? OFF : ofResolution(resolution);
    }

    public static int maskOf(LayerTier... tiers) {
        int mask = 0;
        for (LayerTier tier : tiers) {
            mask |= tier.bit();
        }
        return mask;
    }

    public static int maskOf(Collection<LayerTier> tiers) {
        int mask = 0;
        for (LayerTier tier : tiers) {
            mask |= tier.bit();
        }
        return mask;
    }

    public static boolean maskContains(int mask, LayerTier tier) {
        return tier != OFF && (mask & tier.bit()) != 0;
    }

    /**
     * Highest tier whose resolution does not exceed {@code maxResolution}.
     * Returns {@link #OFF} when nothing qualifies.
     */
    public static LayerTier highestAtOrBelow(int maxResolution) {
        for (int i = ASCENDING.length - 1; i >= 0; i--) {
            if (ASCENDING[i].resolution <= maxResolution) {
                return ASCENDING[i];
            }
        }
        return OFF;
    }

    /** The lower-resolution of the two. Used to intersect a ceiling with a layer cap. */
    public LayerTier min(LayerTier other) {
        return this.resolution <= other.resolution ? this : other;
    }

    @Override
    public String toString() {
        return this == OFF ? "off" : resolution + "x";
    }
}
