package morltal.being.layer;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The set of layer descriptors known to this game session, indexed and pre-ordered.
 *
 * <p>Ordering is computed once at construction. Building a stack afterwards is a filter
 * plus a walk over an already-sorted list — no sorting, no tree building, no allocation
 * proportional to the total layer count.
 */
public final class LayerRegistry {

    private final Map<LayerKey, LayerDef> byKey;
    private final List<LayerDef> ordered;

    private LayerRegistry(Map<LayerKey, LayerDef> byKey, List<LayerDef> ordered) {
        this.byKey = byKey;
        this.ordered = ordered;
    }

    public static LayerRegistry empty() {
        return new LayerRegistry(Map.of(), List.of());
    }

    /** @throws IllegalStateException if two descriptors share a key */
    public static LayerRegistry of(Collection<LayerDef> defs) {
        Map<LayerKey, LayerDef> byKey = new LinkedHashMap<>(defs.size() * 2);
        for (LayerDef def : defs) {
            if (byKey.putIfAbsent(def.key(), def) != null) {
                throw new IllegalStateException("Duplicate layer key: " + def.key());
            }
        }
        return new LayerRegistry(Collections.unmodifiableMap(byKey), List.copyOf(LayerOrdering.order(defs)));
    }

    /** Every descriptor, in draw order. */
    public List<LayerDef> ordered() {
        return ordered;
    }

    public Optional<LayerDef> find(LayerKey key) {
        return Optional.ofNullable(byKey.get(key));
    }

    public boolean contains(LayerKey key) {
        return byKey.containsKey(key);
    }

    public int size() {
        return byKey.size();
    }

    public Collection<LayerDef> all() {
        return byKey.values();
    }

    /** Descriptors in one category, in draw order. */
    public List<LayerDef> byCategory(LayerCategory category) {
        return ordered.stream().filter(def -> def.key().category() == category).toList();
    }

    /** The subset of this registry whose layers are active for a given entity. */
    public List<LayerDef> active(Predicate<LayerDef> isActive) {
        return ordered.stream().filter(isActive).toList();
    }

    /** Convenience: build a stack from the active subset. */
    public LayerStack buildStack(Predicate<LayerDef> isActive, VariantPicker picker) {
        return LayerStack.build(active(isActive), picker);
    }

    /** Union of the tiers shipped by every layer. This is the pack's overall capability mask. */
    public int packTierMask() {
        int mask = 0;
        for (LayerDef def : ordered) {
            mask |= def.tierMask();
        }
        return mask;
    }
}
