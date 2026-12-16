package morltal.being.layer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CompositeCacheTest {

    @Test
    void storesAndReturnsValues() {
        CompositeCache<String, Integer> cache = new CompositeCache<>(4);
        cache.put("a", 1);

        assertEquals(1, cache.get("a").orElseThrow());
        assertTrue(cache.get("missing").isEmpty());
        assertTrue(cache.contains("a"));
        assertEquals(1, cache.size());
    }

    @Test
    void evictsTheLeastRecentlyUsedEntry() {
        CompositeCache<String, Integer> cache = new CompositeCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);

        // touch "a" so "b" becomes the least recently used
        cache.get("a");
        cache.put("c", 3);

        assertEquals(2, cache.size());
        assertTrue(cache.contains("a"), "recently used entry survives");
        assertTrue(cache.contains("c"), "new entry survives");
        assertFalse(cache.contains("b"), "untouched entry is evicted");
    }

    @Test
    void computeIfAbsentBuildsOnceThenReuses() {
        CompositeCache<String, int[]> cache = new CompositeCache<>(4);
        int[] first = cache.computeIfAbsent("k", () -> new int[]{1});
        int[] second = cache.computeIfAbsent("k", () -> new int[]{2});

        assertSame(first, second, "the factory must not run on a hit");
        assertEquals(1, first[0]);
    }

    @Test
    void clearEmptiesTheCache() {
        CompositeCache<String, Integer> cache = new CompositeCache<>(4);
        cache.put("a", 1);
        cache.clear();
        assertEquals(0, cache.size());
        assertTrue(cache.get("a").isEmpty());
    }

    @Test
    void capacityMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> new CompositeCache<>(0));
        assertThrows(IllegalArgumentException.class, () -> new CompositeCache<>(-3));
    }

    @Test
    void evictionListenerSeesEvictedAndClearedValues() {
        java.util.List<String> evicted = new java.util.ArrayList<>();
        CompositeCache<String, String> cache = new CompositeCache<>(2, evicted::add);

        cache.put("a", "A");
        cache.put("b", "B");
        cache.get("a");
        cache.put("c", "C");

        assertEquals(java.util.List.of("B"), evicted, "the least recently used value is reported");

        cache.clear();
        assertEquals(3, evicted.size());
        assertTrue(evicted.containsAll(java.util.List.of("B", "A", "C")));
        assertEquals(0, cache.size());
    }

    @Test
    void compositeKeyMatchesByStackAndCeiling() {
        CompositeCache<CompositeKey, String> cache = new CompositeCache<>(8);
        LayerStack stack = LayerStack.build(
                java.util.List.of(LayerDef.uniform(LayerKey.of(LayerCategory.BODY, "torso"), 0,
                        LayerTier.X16, LayerTier.X32, java.util.List.of("01"))),
                VariantPicker.first());

        CompositeKey at32 = CompositeKey.of(stack, LayerTier.X32);
        CompositeKey at64 = CompositeKey.of(stack, LayerTier.X64);
        cache.put(at32, "32");

        assertEquals("32", cache.get(at32).orElseThrow());
        assertTrue(cache.get(at64).isEmpty(), "the same stack at another ceiling is a different entry");
    }
}
