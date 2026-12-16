package morltal.being.layer;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LayerCompositorTest {

    private static final int RED = 0xFFFF0000;
    private static final int GREEN = 0xFF00FF00;
    private static final int BLUE = 0xFF0000FF;
    private static final int CLEAR = 0x00000000;

    private static DrawOp op(String path, LayerTier tier) {
        return new DrawOp(LayerKey.of(LayerCategory.BODY, path), tier, "01", 1);
    }

    private static PixelSource sourceOf(DrawOp op, PixelData data) {
        return candidate -> candidate.equals(op) ? data : null;
    }

    @Test
    void emptyInputProducesTheEmptyComposite() {
        assertTrue(LayerCompositor.compose(List.of(), PixelSource.empty()).isEmpty());
        assertTrue(LayerCompositor.compose(null, PixelSource.empty()).isEmpty());
        assertTrue(LayerCompositor.compose(List.of(op("torso", LayerTier.X32)), null).isEmpty());
        assertEquals(0, LayerCompositor.Composite.EMPTY.width());
    }

    @Test
    void aLayerWithNoPixelsIsSkippedNotFatal() {
        DrawOp torso = op("torso", LayerTier.X32);
        DrawOp coat = op("coat", LayerTier.X32);

        LayerCompositor.Composite result = LayerCompositor.compose(
                List.of(torso, coat),
                candidate -> candidate.equals(torso) ? PixelData.filled(2, 2, RED) : null);

        assertEquals(1, result.layersDrawn(), "only the torso produced pixels");
        assertEquals(2, result.width());
        for (int pixel : result.pixels()) {
            assertEquals(RED, pixel);
        }
    }

    @Test
    void laterLayersDrawOverEarlierOnes() {
        DrawOp bottom = op("torso", LayerTier.X32);
        DrawOp top = op("coat", LayerTier.X32);

        PixelSource source = candidate -> candidate.equals(bottom)
                ? PixelData.filled(2, 2, RED)
                : PixelData.filled(2, 2, BLUE);

        LayerCompositor.Composite result = LayerCompositor.compose(List.of(bottom, top), source);
        assertEquals(2, result.layersDrawn());
        for (int pixel : result.pixels()) {
            assertEquals(BLUE, pixel, "an opaque upper layer replaces what is underneath");
        }
    }

    @Test
    void orderMattersAndTheCompositorNeverReorders() {
        DrawOp a = op("a", LayerTier.X32);
        DrawOp b = op("b", LayerTier.X32);
        PixelSource source = candidate -> candidate.equals(a)
                ? PixelData.filled(1, 1, RED)
                : PixelData.filled(1, 1, BLUE);

        assertEquals(BLUE, LayerCompositor.compose(List.of(a, b), source).pixel(0, 0));
        assertEquals(RED, LayerCompositor.compose(List.of(b, a), source).pixel(0, 0));
    }

    @Test
    void fullyTransparentPixelsLeaveTheDestinationUntouched() {
        assertEquals(RED, LayerCompositor.blend(RED, CLEAR));
        assertEquals(RED, LayerCompositor.blend(RED, 0x00FF00FF));
        assertEquals(BLUE, LayerCompositor.blend(RED, BLUE));
    }

    @Test
    void halfTransparentSourceBlends() {
        // 50% red over opaque blue
        int result = LayerCompositor.blend(0xFF0000FF, 0x80FF0000);

        int alpha = (result >>> 24) & 0xFF;
        int red = (result >>> 16) & 0xFF;
        int green = (result >>> 8) & 0xFF;
        int blue = result & 0xFF;

        assertEquals(255, alpha, "opaque destination keeps the result opaque");
        assertTrue(red >= 126 && red <= 129, "red should be about half, was " + red);
        assertEquals(0, green);
        assertTrue(blue >= 125 && blue <= 129, "blue should be about half, was " + blue);
    }

    @Test
    void transparentDestinationTakesTheSourceColourAndAlpha() {
        int result = LayerCompositor.blend(CLEAR, 0x80FF0000);
        assertEquals(0x80FF0000, result);
    }

    @Test
    void blendClampsInsteadOfWrapping() {
        int bright = 0xFFFFFFFF;
        int result = LayerCompositor.blend(bright, bright);
        assertEquals(0xFFFFFFFF, result);

        int almost = LayerCompositor.blend(0xFFFEFEFE, 0xF0FFFFFF);
        assertEquals(255, (almost >>> 24) & 0xFF);
        assertTrue(((almost >>> 16) & 0xFF) >= 254, "channels must not wrap to a low value");
    }

    @Test
    void canvasTakesTheLargestLayerAndSmallerLayersAreScaledUp() {
        DrawOp small = op("small", LayerTier.X16);
        DrawOp big = op("big", LayerTier.X32);
        LayerCompositor.Composite result = LayerCompositor.compose(List.of(small, big), candidate -> {
            if (candidate.equals(small)) {
                return PixelData.filled(1, 1, RED);
            }
            // a 2x2 canvas with one transparent pixel so the scaled red shows through
            return PixelData.of(2, 2, new int[]{CLEAR, CLEAR, CLEAR, CLEAR});
        });

        assertEquals(2, result.width());
        assertEquals(2, result.height());
        for (int i = 0; i < 4; i++) {
            assertEquals(RED, result.pixels()[i], "the 1x1 red layer should cover the 2x2 canvas");
        }
    }

    @Test
    void scalingIsNearestNeighbourNotInterpolated() {
        // 2x1: red, blue  ->  scaled to 4x2 should give red,red,blue,blue on both rows
        PixelData checker = PixelData.of(2, 1, new int[]{RED, BLUE});
        PixelData canvas = PixelData.of(4, 2, new int[8]);

        LayerCompositor.Composite result = LayerCompositor.composePixels(List.of(canvas, checker));

        int[] row0 = java.util.Arrays.copyOfRange(result.pixels(), 0, 4);
        assertEquals(RED, row0[0]);
        assertEquals(RED, row0[1]);
        assertEquals(BLUE, row0[2]);
        assertEquals(BLUE, row0[3]);
    }

    @Test
    void composePixelsMatchesTheBlendOfTwoLayers() {
        PixelData bottom = PixelData.filled(2, 2, RED);
        PixelData top = PixelData.filled(2, 2, 0x800000FF);

        LayerCompositor.Composite result = LayerCompositor.composePixels(List.of(bottom, top));
        int expected = LayerCompositor.blend(RED, 0x800000FF);

        assertEquals(2, result.layersDrawn());
        for (int pixel : result.pixels()) {
            assertEquals(expected, pixel);
        }
    }

    @Test
    void pixelDataOwnsItsBuffer() {
        int[] raw = {RED, BLUE, GREEN, RED};
        PixelData data = PixelData.of(2, 2, raw);
        raw[0] = 0;

        assertEquals(RED, data.pixel(0, 0), "mutating the caller's array must not change the data");

        int[] copy = data.pixels();
        copy[1] = 0;
        assertEquals(BLUE, data.pixel(1, 0), "mutating the returned copy must not change the data");
    }

    @Test
    void pixelDataRejectsInconsistentDimensions() {
        assertThrows(IllegalArgumentException.class, () -> new PixelData(2, 2, new int[3]));
        assertThrows(IllegalArgumentException.class, () -> new PixelData(0, 2, new int[0]));
        assertThrows(IllegalArgumentException.class, () -> new PixelData(2, 2, null));
    }

    @Test
    void compositeKeyNeedsARealCeiling() {
        CompositeKey key = CompositeKey.of(LayerStack.EMPTY, LayerTier.X32);
        assertEquals(LayerStack.EMPTY.hash(), key.layerHash());
        assertEquals(LayerTier.X32, key.ceiling());

        assertThrows(IllegalArgumentException.class, () -> new CompositeKey(1L, LayerTier.OFF));
        assertThrows(IllegalArgumentException.class, () -> new CompositeKey(1L, null));
    }
}
