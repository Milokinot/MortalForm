package morltal.being.layer;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LayerStackTest {

    private static LayerDef torso() {
        return LayerDef.uniform(LayerKey.of(LayerCategory.BODY, "torso"), 0,
                LayerTier.X16, LayerTier.X128, List.of("01", "02"));
    }

    private static LayerDef head() {
        return LayerDef.uniform(LayerKey.of(LayerCategory.BODY, "head"), 0,
                LayerTier.X32, LayerTier.X64, List.of("01", "02"));
    }

    private static LayerDef coat() {
        return new LayerDef(LayerKey.of(LayerCategory.CLOTHES, "coat"), 0,
                LayerTier.X64, LayerTier.X128,
                Set.of(LayerTier.X64, LayerTier.X128), List.of("01"));
    }

    @Test
    void buildPicksAVariantPerLayerInDrawOrder() {
        LayerStack stack = LayerStack.build(List.of(coat(), torso(), head()), VariantPicker.byIndex(0));

        assertEquals(3, stack.size());
        List<LayerKey> keys = stack.entries().stream().map(entry -> entry.def().key()).toList();
        assertEquals(List.of(
                LayerKey.of(LayerCategory.BODY, "head"),
                LayerKey.of(LayerCategory.BODY, "torso"),
                LayerKey.of(LayerCategory.CLOTHES, "coat")
        ), keys);
    }

    @Test
    void pickerThatReturnsAnUnknownVariantIsRejectedLoudly() {
        assertThrows(IllegalArgumentException.class,
                () -> LayerStack.build(List.of(torso()), def -> "99"));
    }

    @Test
    void hashIsStableAndContentSensitive() {
        LayerStack a = LayerStack.build(List.of(torso(), head()), VariantPicker.byIndex(0));
        LayerStack b = LayerStack.build(List.of(head(), torso()), VariantPicker.byIndex(0));

        assertEquals(a.hash(), b.hash(), "same content in a different input order must hash the same");
        assertEquals(a.entries(), b.entries());

        LayerStack different = LayerStack.build(List.of(torso(), head()), VariantPicker.byIndex(1));
        assertNotEquals(a.hash(), different.hash(), "a different variant pick must change the hash");

        LayerStack smaller = LayerStack.build(List.of(torso()), VariantPicker.byIndex(0));
        assertNotEquals(a.hash(), smaller.hash(), "dropping a layer must change the hash");
    }

    @Test
    void emptyStackIsAPlaceholderNotABug() {
        LayerStack empty = LayerStack.EMPTY;
        assertTrue(empty.isEmpty());
        assertEquals(0, empty.size());
        assertTrue(empty.resolve(LayerTier.X128).isEmpty());
        assertEquals(LayerStack.build(List.of(), VariantPicker.first()).hash(), empty.hash());
    }

    @Test
    void resolveAppliesFallbackPerLayerIndependently() {
        LayerStack stack = LayerStack.build(List.of(torso(), head(), coat()), VariantPicker.byIndex(0));

        // At 128: head caps at 64, coat ships 128, torso ships 128
        List<DrawOp> at128 = stack.resolve(LayerTier.X128);
        assertEquals(3, at128.size());
        assertEquals(LayerTier.X64, tierOf(at128, "head"));
        assertEquals(LayerTier.X128, tierOf(at128, "torso"));
        assertEquals(LayerTier.X128, tierOf(at128, "coat"));

        // At 32: coat has minTier 64 -> dropped entirely
        List<DrawOp> at32 = stack.resolve(LayerTier.X32);
        assertEquals(2, at32.size());
        assertEquals(LayerTier.X32, tierOf(at32, "head"));
        assertEquals(LayerTier.X32, tierOf(at32, "torso"));
        assertNull(tierOf(at32, "coat"), "a layer below its minTier must not draw at all");

        // At 16: head minTier is 32 -> dropped
        List<DrawOp> at16 = stack.resolve(LayerTier.X16);
        assertEquals(1, at16.size());
        assertEquals(LayerTier.X16, tierOf(at16, "torso"));

        assertTrue(stack.resolve(LayerTier.OFF).isEmpty());
    }

    @Test
    void resolvePreservesBottomToTopOrder() {
        LayerStack stack = LayerStack.build(List.of(torso(), coat()), VariantPicker.byIndex(0));
        List<String> order = stack.resolve(LayerTier.X128).stream().map(op -> op.key().path()).toList();
        assertEquals(List.of("torso", "coat"), order);
    }

    @Test
    void ofNormalizesEntryOrder() {
        LayerDef t = torso();
        LayerDef c = coat();
        LayerStack stack = LayerStack.of(List.of(
                new LayerStack.Entry(c, "01"),
                new LayerStack.Entry(t, "02")
        ));

        assertEquals(List.of(t.key(), c.key()),
                stack.entries().stream().map(entry -> entry.def().key()).toList());
        assertEquals("02", stack.entries().get(0).variant());
    }

    @Test
    void ofRejectsDuplicateKeys() {
        LayerDef t = torso();
        assertThrows(IllegalArgumentException.class, () -> LayerStack.of(List.of(
                new LayerStack.Entry(t, "01"),
                new LayerStack.Entry(t, "02")
        )));
    }

    @Test
    void seededPickerIsDeterministicPerSeedAndVariesAcrossSeeds() {
        LayerDef def = torso();
        String first = VariantPicker.seeded(1234L).pick(def);
        assertEquals(first, VariantPicker.seeded(1234L).pick(def));

        boolean sawDifference = false;
        for (long seed = 0; seed < 64; seed++) {
            if (!VariantPicker.seeded(seed).pick(def).equals(first)) {
                sawDifference = true;
                break;
            }
        }
        assertTrue(sawDifference, "seeded picker must not always return the same variant");
    }

    @Test
    void registrySortsOnceAndFindsByKey() {
        LayerRegistry registry = LayerRegistry.of(List.of(coat(), torso(), head()));

        assertEquals(3, registry.size());
        assertTrue(registry.find(LayerKey.of(LayerCategory.BODY, "head")).isPresent());
        assertTrue(registry.find(LayerKey.of(LayerCategory.BODY, "missing")).isEmpty());
        assertEquals(List.of("head", "torso", "coat"),
                registry.ordered().stream().map(def -> def.key().path()).toList());
        assertEquals(2, registry.byCategory(LayerCategory.BODY).size());
        assertEquals(1, registry.active(def -> def.key().category() == LayerCategory.CLOTHES).size());
    }

    @Test
    void registryRejectsDuplicateKeys() {
        assertThrows(IllegalStateException.class, () -> LayerRegistry.of(List.of(torso(), torso())));
    }

    @Test
    void drawOpTexturePathFollowsTheConvention() {
        LayerDef def = LayerDef.uniform(LayerKey.of(LayerCategory.GENDER, "chest/upper"), 0,
                LayerTier.X32, LayerTier.X32, List.of("01", "02"));
        DrawOp op = new DrawOp(def.key(), LayerTier.X32, "02", 2);

        assertEquals("gender/32/chest/upper/02", op.texturePath());
    }

    private static LayerTier tierOf(List<DrawOp> ops, String pathSegment) {
        return ops.stream()
                .filter(op -> op.key().segment().equals(pathSegment))
                .map(DrawOp::tier)
                .findFirst()
                .orElse(null);
    }
}
