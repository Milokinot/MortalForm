package morltal.being.layer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The resolved layer list for one entity: which layers it has, in what order, with which
 * variant picked.
 *
 * <p>A stack is immutable and carries a 64-bit hash of its contents. The hash is what the
 * server sends and the client compares: if it matches the last one seen for that entity,
 * the client skips recompositing entirely. Most ticks change nothing, and that is the
 * single biggest optimization in the system.
 */
public final class LayerStack {

    /** One layer in the stack: its descriptor plus the variant chosen for this entity. */
    public record Entry(LayerDef def, String variant) {
        public Entry {
            if (def == null) {
                throw new IllegalArgumentException("def is required");
            }
            if (variant == null || !def.hasVariant(variant)) {
                throw new IllegalArgumentException("Layer " + def.key() + " has no variant '" + variant
                        + "' (available: " + def.variants() + ")");
            }
        }
    }

    private static final long FNV_OFFSET = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    public static final LayerStack EMPTY = new LayerStack(List.of());

    private final List<Entry> entries;
    private final long hash;

    private LayerStack(List<Entry> entries) {
        this.entries = List.copyOf(entries);
        this.hash = computeHash(this.entries);
    }

    /** Builds a stack from all defs in {@code defs}, picking a variant for each. */
    public static LayerStack build(Collection<LayerDef> defs, VariantPicker picker) {
        if (defs.isEmpty()) {
            return EMPTY;
        }
        List<LayerDef> ordered = LayerOrdering.order(defs);
        List<Entry> entries = new ArrayList<>(ordered.size());
        for (LayerDef def : ordered) {
            String variant = picker.pick(def);
            if (variant == null || !def.hasVariant(variant)) {
                throw new IllegalArgumentException("Picker returned unknown variant '" + variant
                        + "' for " + def.key() + " (available: " + def.variants() + ")");
            }
            entries.add(new Entry(def, variant));
        }
        return new LayerStack(entries);
    }

    /**
     * Builds a stack from explicit entries. Order is normalized by {@link LayerOrdering},
     * so the caller's list order does not matter.
     */
    public static LayerStack of(Collection<Entry> entries) {
        if (entries.isEmpty()) {
            return EMPTY;
        }
        Map<LayerKey, Entry> byKey = new LinkedHashMap<>();
        List<LayerDef> defs = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            Entry previous = byKey.put(entry.def().key(), entry);
            if (previous != null) {
                throw new IllegalArgumentException("Duplicate layer in stack: " + entry.def().key());
            }
            defs.add(entry.def());
        }
        List<LayerDef> ordered = LayerOrdering.order(defs);
        List<Entry> normalized = new ArrayList<>(ordered.size());
        for (LayerDef def : ordered) {
            normalized.add(byKey.get(def.key()));
        }
        return new LayerStack(normalized);
    }

    /** Shorthand for {@link #build} over a registry. */
    public static LayerStack build(LayerRegistry registry, VariantPicker picker) {
        return build(registry.ordered(), picker);
    }

    /** Entries in draw order, bottom to top. */
    public List<Entry> entries() {
        return entries;
    }

    public long hash() {
        return hash;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public int size() {
        return entries.size();
    }

    /**
     * Resolves every layer against a tier ceiling, applying per-layer fallback and
     * dropping anything that cannot draw.
     *
     * <p>Never upscales. A 16x layer asked for at 128x comes back at 16x. A layer whose
     * {@code minTier} is above the ceiling is dropped rather than drawn at a tier it
     * refuses to ship.
     *
     * @param ceiling the highest tier the client may draw, or {@link LayerTier#OFF} to
     *                resolve to nothing
     * @return draw operations in order, bottom to top. Empty when nothing can draw.
     */
    public List<DrawOp> resolve(LayerTier ceiling) {
        if (ceiling == null || ceiling.isOff() || entries.isEmpty()) {
            return List.of();
        }
        List<DrawOp> ops = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            LayerTier tier = entry.def().resolveTier(ceiling);
            if (tier.isOff()) {
                continue;
            }
            ops.add(new DrawOp(entry.def().key(), tier, entry.variant(), entry.def().key().depth()));
        }
        return ops;
    }

    private static long computeHash(List<Entry> entries) {
        long h = FNV_OFFSET;
        h = mix(h, entries.size());
        for (Entry entry : entries) {
            h = mix(h, entry.def().key().category().rank());
            String path = entry.def().key().path();
            h = mix(h, path.length());
            for (int i = 0; i < path.length(); i++) {
                h = mix(h, path.charAt(i));
            }
            String variant = entry.variant();
            h = mix(h, variant.length());
            for (int i = 0; i < variant.length(); i++) {
                h = mix(h, variant.charAt(i));
            }
            h = mix(h, entry.def().tierMask());
        }
        return h;
    }

    private static long mix(long h, long value) {
        h ^= value;
        h *= FNV_PRIME;
        return h;
    }

    @Override
    public String toString() {
        return "LayerStack[" + entries.size() + " layers, hash=" + Long.toHexString(hash) + "]";
    }
}
