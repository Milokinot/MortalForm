package morltal.being.layer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The descriptor for one layer: what it is, when it may draw, and which texture variants
 * exist for it.
 *
 * <p>{@code availableTiers} is what the pack actually ships. It is separate from
 * {@code minTier}/{@code maxTier}, which are the layer's own quality policy: a layer can
 * permit 128x while shipping only 32x and 64x, and the fallback resolution handles it
 * without a special case.
 *
 * <p>The policy may be <b>narrower</b> than reality. A pack can carry a 128x master while
 * a layer caps itself at 64x for style consistency with the rest of the set; the 128x file
 * is simply never selected. That is allowed on purpose rather than rejected, and the
 * texture hub surfaces it — it shows which tiers exist <em>and</em> which one is in use
 * after fallback, so an unused tier is visible instead of silently dead.
 *
 * @param key            identity
 * @param order          sibling draw order. Lower draws first. Ties break on the layer's
 *                       path segment, so ordering is deterministic across machines.
 * @param minTier        lowest tier this layer is allowed to render at
 * @param maxTier        highest tier this layer is allowed to render at
 * @param availableTiers tiers the pack actually ships. Never contains {@link LayerTier#OFF}.
 * @param variants       variant names, e.g. {@code ["01", "02"]}. At least one.
 */
public record LayerDef(
        LayerKey key,
        int order,
        LayerTier minTier,
        LayerTier maxTier,
        Set<LayerTier> availableTiers,
        List<String> variants
) {

    private static final Pattern VARIANT = Pattern.compile("[a-z0-9_-]+");

    public LayerDef {
        if (key == null) {
            throw new IllegalArgumentException("key is required");
        }
        requireTier(minTier, "minTier");
        requireTier(maxTier, "maxTier");
        if (maxTier.resolution() < minTier.resolution()) {
            throw new IllegalArgumentException(
                    "maxTier " + maxTier + " is below minTier " + minTier + " on " + key);
        }
        if (availableTiers == null || availableTiers.isEmpty()) {
            throw new IllegalArgumentException("availableTiers must not be empty on " + key);
        }
        EnumSet<LayerTier> tiers = EnumSet.noneOf(LayerTier.class);
        for (LayerTier tier : availableTiers) {
            requireTier(tier, "availableTiers");
            tiers.add(tier);
        }
        availableTiers = Collections.unmodifiableSet(tiers);

        if (variants == null || variants.isEmpty()) {
            throw new IllegalArgumentException("variants must not be empty on " + key);
        }
        List<String> normalized = new ArrayList<>(variants.size());
        Set<String> seen = new LinkedHashSet<>();
        for (String variant : variants) {
            if (variant == null || !VARIANT.matcher(variant).matches()) {
                throw new IllegalArgumentException("Invalid variant name '" + variant + "' on " + key);
            }
            if (!seen.add(variant)) {
                throw new IllegalArgumentException("Duplicate variant '" + variant + "' on " + key);
            }
            normalized.add(variant);
        }
        variants = List.copyOf(normalized);
    }

    private static void requireTier(LayerTier tier, String name) {
        if (tier == null) {
            throw new IllegalArgumentException(name + " is required");
        }
        if (tier.isOff()) {
            throw new IllegalArgumentException(name + " must not be OFF");
        }
    }

    /** Convenience factory for a layer that ships every tier from {@code minTier} to {@code maxTier}. */
    public static LayerDef uniform(LayerKey key, int order, LayerTier minTier, LayerTier maxTier,
                                   List<String> variants) {
        EnumSet<LayerTier> tiers = EnumSet.noneOf(LayerTier.class);
        for (LayerTier tier : LayerTier.ascending()) {
            if (tier.resolution() >= minTier.resolution() && tier.resolution() <= maxTier.resolution()) {
                tiers.add(tier);
            }
        }
        return new LayerDef(key, order, minTier, maxTier, tiers, variants);
    }

    /**
     * Highest tier this layer can actually draw at, given a ceiling.
     *
     * <p>The effective resolution is the lower of {@code ceiling} and this layer's
     * {@code maxTier}; the result is the best shipped tier at or below that, and never
     * above {@code minTier}. Returns {@link LayerTier#OFF} when nothing qualifies.
     *
     * <p>Never upscales: a 16x layer asked for at 128x returns 16x.
     */
    public LayerTier resolveTier(LayerTier ceiling) {
        if (ceiling == null || ceiling.isOff()) {
            return LayerTier.OFF;
        }
        LayerTier effective = maxTier.min(ceiling);
        if (effective.resolution() < minTier.resolution()) {
            return LayerTier.OFF;
        }
        LayerTier best = LayerTier.OFF;
        for (LayerTier tier : availableTiers) {
            if (tier.resolution() <= effective.resolution() && tier.resolution() > best.resolution()) {
                best = tier;
            }
        }
        if (best.resolution() < minTier.resolution()) {
            return LayerTier.OFF;
        }
        return best;
    }

    /** Mask of the tiers this layer ships. */
    public int tierMask() {
        return LayerTier.maskOf(availableTiers);
    }

    public LayerDef withOrder(int newOrder) {
        return new LayerDef(key, newOrder, minTier, maxTier, availableTiers, variants);
    }

    public boolean hasVariant(String variant) {
        return variants.contains(variant);
    }

    public int variantIndex(String variant) {
        return variants.indexOf(variant);
    }
}
