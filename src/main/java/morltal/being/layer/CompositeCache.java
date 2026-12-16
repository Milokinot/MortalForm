package morltal.being.layer;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Bounded LRU cache for composited results, keyed by {@link CompositeKey}.
 *
 * <p>Not thread-safe by design: it is owned by the render thread and nothing else. Adding
 * a lock would buy contention in the hottest path in exchange for nothing.
 *
 * <p>Access order matters here — a composite that keeps getting drawn should survive
 * eviction, and one that was drawn once and never again should not.
 */
public final class CompositeCache<K, V> {

    private final int maxEntries;
    private final java.util.function.Consumer<V> onEvict;
    private final LinkedHashMap<K, V> entries;

    public CompositeCache(int maxEntries) {
        this(maxEntries, null);
    }

    /**
     * @param onEvict notified for every value that leaves the cache, by eviction or by
     *                {@link #clear()}. Used to release native texture memory. Must not
     *                re-enter this cache.
     */
    public CompositeCache(int maxEntries, java.util.function.Consumer<V> onEvict) {
        if (maxEntries < 1) {
            throw new IllegalArgumentException("maxEntries must be at least 1, got " + maxEntries);
        }
        this.maxEntries = maxEntries;
        this.onEvict = onEvict;
        this.entries = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                if (size() <= CompositeCache.this.maxEntries) {
                    return false;
                }
                if (CompositeCache.this.onEvict != null) {
                    CompositeCache.this.onEvict.accept(eldest.getValue());
                }
                return true;
            }
        };
    }

    public Optional<V> get(K key) {
        return Optional.ofNullable(entries.get(key));
    }

    public void put(K key, V value) {
        entries.put(key, value);
    }

    /** Returns the cached value, computing and storing it on a miss. */
    public V computeIfAbsent(K key, java.util.function.Supplier<V> factory) {
        V existing = entries.get(key);
        if (existing != null) {
            return existing;
        }
        V created = factory.get();
        entries.put(key, created);
        return created;
    }

    public boolean contains(K key) {
        return entries.containsKey(key);
    }

    public int size() {
        return entries.size();
    }

    public int maxEntries() {
        return maxEntries;
    }

    /** Discards everything, notifying the eviction listener for each value. */
    public void clear() {
        if (onEvict != null && !entries.isEmpty()) {
            for (V value : new java.util.ArrayList<>(entries.values())) {
                onEvict.accept(value);
            }
        }
        entries.clear();
    }
}
