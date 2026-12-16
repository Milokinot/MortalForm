package morltal.being.layer;

/**
 * One resolved draw step: which layer, at which tier, with which variant.
 *
 * <p>Produced by {@link LayerStack#resolve(LayerTier)}. This is the only thing the
 * compositor needs — it has already had every policy decision made for it.
 *
 * @param key     the layer being drawn
 * @param tier    the tier it resolved to, after ceiling and fallback. Never {@link LayerTier#OFF}.
 * @param variant the variant name, e.g. {@code "01"}
 * @param depth   nesting depth of the layer, for debugging and for packs that care
 */
public record DrawOp(LayerKey key, LayerTier tier, String variant, int depth) {

    public DrawOp {
        if (key == null) {
            throw new IllegalArgumentException("key is required");
        }
        if (tier == null || tier.isOff()) {
            throw new IllegalArgumentException("DrawOp tier must be a real tier, got " + tier);
        }
        if (variant == null) {
            throw new IllegalArgumentException("variant is required");
        }
    }

    /** Texture path relative to {@code assets/mortal-form/textures/}, without extension. */
    public String texturePath() {
        return key.category().name().toLowerCase(java.util.Locale.ROOT)
                + "/" + tier.resolution()
                + "/" + key.path()
                + "/" + variant;
    }

    @Override
    public String toString() {
        return key + "@" + tier + ":" + variant;
    }
}
