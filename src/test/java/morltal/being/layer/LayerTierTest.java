package morltal.being.layer;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LayerTierTest {

    @Test
    void everyTierIsAPowerOfTwoAndOffIsZero() {
        assertEquals(0, LayerTier.OFF.bit());
        assertEquals(1, LayerTier.X2.bit());
        assertEquals(2, LayerTier.X4.bit());
        assertEquals(4, LayerTier.X8.bit());
        assertEquals(8, LayerTier.X16.bit());
        assertEquals(16, LayerTier.X32.bit());
        assertEquals(32, LayerTier.X64.bit());
        assertEquals(64, LayerTier.X128.bit());

        for (LayerTier tier : LayerTier.ascending()) {
            assertEquals(1, Integer.bitCount(tier.bit()), tier + " must be a single bit");
        }
    }

    @Test
    void resolutionRoundTrips() {
        for (LayerTier tier : LayerTier.ascending()) {
            assertEquals(tier, LayerTier.ofResolution(tier.resolution()));
            assertEquals(1, Integer.bitCount(tier.bit()));
            assertTrue(tier.bit() == (tier.bit() & -tier.bit()));
        }
        assertEquals(LayerTier.OFF, LayerTier.ofResolutionOrOff(0));
        assertEquals(LayerTier.X32, LayerTier.ofResolutionOrOff(32));
    }

    @Test
    void rejectsUnsupportedResolutions() {
        assertThrows(IllegalArgumentException.class, () -> LayerTier.ofResolution(3));
        assertThrows(IllegalArgumentException.class, () -> LayerTier.ofResolution(256));
        assertThrows(IllegalArgumentException.class, () -> LayerTier.ofResolution(-2));
        assertThrows(IllegalArgumentException.class, () -> LayerTier.ofResolutionOrOff(6));
    }

    @Test
    void maskIsAUnionAndQueriesInOneTest() {
        int mask = LayerTier.maskOf(LayerTier.X32, LayerTier.X128);
        assertTrue(LayerTier.maskContains(mask, LayerTier.X32));
        assertTrue(LayerTier.maskContains(mask, LayerTier.X128));
        assertFalse(LayerTier.maskContains(mask, LayerTier.X64));
        assertFalse(LayerTier.maskContains(mask, LayerTier.OFF), "OFF never carries a bit");

        assertEquals(LayerTier.maskOf(Set.of(LayerTier.X8, LayerTier.X64)), LayerTier.maskOf(LayerTier.X64, LayerTier.X8));
        assertEquals(LayerTier.maskOf(EnumSet.allOf(LayerTier.class)), LayerTier.maskOf(LayerTier.ascending()));
    }

    @Test
    void highestAtOrBelowNeverUpscales() {
        assertEquals(LayerTier.OFF, LayerTier.highestAtOrBelow(0));
        assertEquals(LayerTier.OFF, LayerTier.highestAtOrBelow(1));
        assertEquals(LayerTier.X2, LayerTier.highestAtOrBelow(2));
        assertEquals(LayerTier.X2, LayerTier.highestAtOrBelow(3));
        assertEquals(LayerTier.X16, LayerTier.highestAtOrBelow(16));
        assertEquals(LayerTier.X16, LayerTier.highestAtOrBelow(31));
        assertEquals(LayerTier.X32, LayerTier.highestAtOrBelow(32));
        assertEquals(LayerTier.X128, LayerTier.highestAtOrBelow(128));
        assertEquals(LayerTier.X128, LayerTier.highestAtOrBelow(9999));
    }

    @Test
    void minPicksTheLowerResolution() {
        assertEquals(LayerTier.X16, LayerTier.X32.min(LayerTier.X16));
        assertEquals(LayerTier.X16, LayerTier.X16.min(LayerTier.X32));
        assertEquals(LayerTier.X64, LayerTier.X64.min(LayerTier.X64));
        assertEquals(LayerTier.OFF, LayerTier.X64.min(LayerTier.OFF));
    }

    @Test
    void ascendingExcludesOffAndIsSorted() {
        LayerTier[] tiers = LayerTier.ascending();
        assertEquals(7, tiers.length);
        for (int i = 1; i < tiers.length; i++) {
            assertTrue(tiers[i - 1].resolution() < tiers[i].resolution());
        }
        for (LayerTier tier : tiers) {
            assertNotEquals(LayerTier.OFF, tier);
        }
    }

    @Test
    void ascendingArrayIsDefensivelyCopied() {
        LayerTier[] first = LayerTier.ascending();
        first[0] = LayerTier.OFF;
        assertNotEquals(LayerTier.OFF, LayerTier.ascending()[0]);
    }
}
