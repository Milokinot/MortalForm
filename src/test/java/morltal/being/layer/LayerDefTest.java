package morltal.being.layer;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LayerDefTest {

    private static LayerDef def(LayerCategory category, String path, LayerTier min, LayerTier max, LayerTier... shipped) {
        EnumSet<LayerTier> tiers = EnumSet.noneOf(LayerTier.class);
        for (LayerTier tier : shipped) {
            tiers.add(tier);
        }
        return new LayerDef(LayerKey.of(category, path), 0, min, max, tiers, List.of("01"));
    }

    @Test
    void fullPackResolvesDownTheLadder() {
        LayerDef torso = LayerDef.uniform(LayerKey.of(LayerCategory.BODY, "torso"), 0,
                LayerTier.X16, LayerTier.X128, List.of("01", "02"));

        assertEquals(LayerTier.X128, torso.resolveTier(LayerTier.X128));
        assertEquals(LayerTier.X64, torso.resolveTier(LayerTier.X64));
        assertEquals(LayerTier.X32, torso.resolveTier(LayerTier.X32));
        assertEquals(LayerTier.X16, torso.resolveTier(LayerTier.X16));
        assertEquals(LayerTier.OFF, torso.resolveTier(LayerTier.X8), "below minTier must drop, not degrade");
        assertEquals(LayerTier.OFF, torso.resolveTier(LayerTier.OFF));
        assertEquals(LayerTier.OFF, torso.resolveTier(null));
    }

    @Test
    void neverUpscalesBeyondWhatThePackShips() {
        LayerDef torso = def(LayerCategory.BODY, "torso", LayerTier.X16, LayerTier.X128,
                LayerTier.X16, LayerTier.X32);

        assertEquals(LayerTier.X32, torso.resolveTier(LayerTier.X128),
                "asked for 128x, ships up to 32x -> 32x, never upscaled");
        assertEquals(LayerTier.X32, torso.resolveTier(LayerTier.X64));
        assertEquals(LayerTier.X16, torso.resolveTier(LayerTier.X16));
        assertEquals(LayerTier.OFF, torso.resolveTier(LayerTier.X8));
    }

    @Test
    void maxTierCapsEvenWhenHigherTiersAreShipped() {
        LayerDef def = new LayerDef(LayerKey.of(LayerCategory.CLOTHES, "coat"), 0,
                LayerTier.X16, LayerTier.X64,
                EnumSet.of(LayerTier.X16, LayerTier.X32, LayerTier.X64, LayerTier.X128),
                List.of("01"));

        assertEquals(LayerTier.X64, def.resolveTier(LayerTier.X128), "maxTier clamps the ceiling");
    }

    @Test
    void policyMayBeNarrowerThanWhatThePackShips() {
        LayerDef def = new LayerDef(LayerKey.of(LayerCategory.CLOTHES, "coat"), 0,
                LayerTier.X16, LayerTier.X32,
                EnumSet.of(LayerTier.X16, LayerTier.X32, LayerTier.X64, LayerTier.X128),
                List.of("01"));

        assertEquals(LayerTier.X32, def.resolveTier(LayerTier.X128),
                "a 128x master exists but policy caps the layer at 32x");
        assertEquals(4, def.availableTiers().size(),
                "the unused tiers stay visible in the definition so the hub can flag them");
    }

    @Test
    void minTierMustBeRespectedOnTheWayDown() {
        LayerDef def = def(LayerCategory.GENDER, "chest/upper", LayerTier.X32, LayerTier.X64,
                LayerTier.X16, LayerTier.X32, LayerTier.X64);

        assertEquals(LayerTier.OFF, def.resolveTier(LayerTier.X16),
                "ships 16x but minTier is 32x, so it must not draw at 16x");
        assertEquals(LayerTier.X32, def.resolveTier(LayerTier.X32));
    }

    @Test
    void offIsNeverAValidTierInADefinition() {
        assertThrows(IllegalArgumentException.class,
                () -> new LayerDef(LayerKey.of(LayerCategory.BODY, "torso"), 0, LayerTier.OFF, LayerTier.X32,
                        Set.of(LayerTier.X32), List.of("01")));
        assertThrows(IllegalArgumentException.class,
                () -> new LayerDef(LayerKey.of(LayerCategory.BODY, "torso"), 0, LayerTier.X16, LayerTier.X32,
                        Set.of(LayerTier.OFF), List.of("01")));
    }

    @Test
    void rejectsIncoherentDefinitions() {
        LayerKey key = LayerKey.of(LayerCategory.BODY, "torso");

        assertThrows(IllegalArgumentException.class,
                () -> new LayerDef(key, 0, LayerTier.X64, LayerTier.X16, Set.of(LayerTier.X16), List.of("01")),
                "maxTier below minTier");

        assertThrows(IllegalArgumentException.class,
                () -> new LayerDef(key, 0, LayerTier.X16, LayerTier.X32, Set.of(), List.of("01")),
                "no tiers at all");

        assertThrows(IllegalArgumentException.class,
                () -> new LayerDef(key, 0, LayerTier.X16, LayerTier.X32, Set.of(LayerTier.X32), List.of()),
                "no variants");

        assertThrows(IllegalArgumentException.class,
                () -> new LayerDef(key, 0, LayerTier.X16, LayerTier.X32, Set.of(LayerTier.X32), List.of("01", "01")),
                "duplicate variant");

        assertThrows(IllegalArgumentException.class,
                () -> new LayerDef(key, 0, LayerTier.X16, LayerTier.X32, Set.of(LayerTier.X32), List.of("01", "BAD NAME")),
                "variant names are [a-z0-9_-]+");
    }

    @Test
    void definitionsAreDefensivelyCopied() {
        EnumSet<LayerTier> tiers = EnumSet.of(LayerTier.X32);
        java.util.ArrayList<String> variants = new java.util.ArrayList<>(List.of("01"));
        LayerDef def = new LayerDef(LayerKey.of(LayerCategory.BODY, "torso"), 0,
                LayerTier.X16, LayerTier.X64, tiers, variants);

        tiers.add(LayerTier.X64);
        variants.add("02");

        assertFalse(def.availableTiers().contains(LayerTier.X64));
        assertEquals(List.of("01"), def.variants());
    }

    @Test
    void variantLookupIsPositional() {
        LayerDef def = LayerDef.uniform(LayerKey.of(LayerCategory.GENDER, "chest"), 0,
                LayerTier.X32, LayerTier.X32, List.of("01", "02", "03"));

        assertTrue(def.hasVariant("02"));
        assertFalse(def.hasVariant("04"));
        assertEquals(1, def.variantIndex("02"));
        assertEquals(-1, def.variantIndex("nope"));
    }
}
