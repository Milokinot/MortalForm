package morltal.being.layer;

/**
 * Chooses which variant of a layer an entity gets.
 *
 * <p>This runs on the server, because the choice is game state: every player must see the
 * same variant index for the same entity. It must also be deterministic — the same entity
 * in the same state has to produce the same pick, or the network will fight itself.
 */
@FunctionalInterface
public interface VariantPicker {

    /** @return a variant name present in {@code def.variants()} */
    String pick(LayerDef def);

    /** Always the first variant. Useful for defaults and tests. */
    static VariantPicker first() {
        return def -> def.variants().get(0);
    }

    /** Fixed index, modulo the variant count. */
    static VariantPicker byIndex(int index) {
        return def -> def.variants().get(Math.floorMod(index, def.variants().size()));
    }

    /**
     * Stable pick from a seed: same seed and same layer, always the same variant.
     * Uses the layer path to decorrelate sibling layers so they do not all pick in lockstep.
     */
    static VariantPicker seeded(long seed) {
        return def -> {
            long h = seed * 0x9E3779B97F4A7C15L;
            for (int i = 0; i < def.key().path().length(); i++) {
                h = (h ^ def.key().path().charAt(i)) * 0x100000001B3L;
            }
            h ^= def.key().category().ordinal() + 1;
            h ^= h >>> 33;
            h *= 0xff51afd7ed558ccdL;
            h ^= h >>> 33;
            return def.variants().get(Math.floorMod(h, def.variants().size()));
        };
    }
}
