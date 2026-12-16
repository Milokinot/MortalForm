package morltal.being.uv;

import morltal.being.layer.PixelData;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UvAtlasTest {

    private static final int RED = 0xFFFF0000;
    private static final int GREEN = 0xFF00FF00;
    private static final int CLEAR = 0x00000000;

    @Test
    void copiesASourceQuadIntoTheTargetRect() {
        PixelData source = PixelData.filled(64, 64, RED);
        UvLayout layout = UvLayout.of(UvFace.NORTH, UvQuad.of(20, 20, 28, 32));
        Map<UvFace, UvQuad> targets = Map.of(UvFace.NORTH, UvQuad.of(0, 0, 8, 12));

        PixelData atlas = UvAtlas.bake(64, source, layout, targets);

        assertEquals(RED, atlas.pixel(0, 0));
        assertEquals(RED, atlas.pixel(7, 11));
        assertEquals(CLEAR, atlas.pixel(8, 0));
    }

    @Test
    void samplesTheRightSourcePixel() {
        // A 64x64 atlas where every column has its own colour, so a copy error is visible.
        int[] pixels = new int[64 * 64];
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                pixels[y * 64 + x] = 0xFF000000 | x;
            }
        }
        PixelData source = PixelData.of(64, 64, pixels);
        UvLayout layout = UvLayout.of(UvFace.NORTH, UvQuad.of(10, 10, 18, 20));
        Map<UvFace, UvQuad> targets = Map.of(UvFace.NORTH, UvQuad.of(0, 0, 8, 10));

        PixelData atlas = UvAtlas.bake(64, source, layout, targets);

        // Target column 0 reads source column 10, column 7 reads source column 17.
        assertEquals(0xFF00000A, atlas.pixel(0, 0));
        assertEquals(0xFF000011, atlas.pixel(7, 0));
    }

    @Test
    void facesWithoutATargetStayTransparent() {
        PixelData source = PixelData.filled(64, 64, RED);
        UvLayout layout = UvLayout.uniform(UvQuad.of(0, 0, 8, 8));
        Map<UvFace, UvQuad> targets = Map.of(UvFace.NORTH, UvQuad.of(0, 0, 8, 8));

        PixelData atlas = UvAtlas.bake(64, source, layout, targets);

        assertEquals(RED, atlas.pixel(0, 0));
        assertEquals(CLEAR, atlas.pixel(40, 40));
    }

    @Test
    void differentFacesCanReadDifferentRegions() {
        int[] pixels = new int[64 * 64];
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                pixels[y * 64 + x] = x < 32 ? RED : GREEN;
            }
        }
        PixelData source = PixelData.of(64, 64, pixels);
        UvLayout layout = new UvLayout(Map.of(
                UvFace.NORTH, UvQuad.of(0, 0, 8, 8),
                UvFace.SOUTH, UvQuad.of(40, 0, 48, 8)));
        Map<UvFace, UvQuad> targets = Map.of(
                UvFace.NORTH, UvQuad.of(0, 0, 8, 8),
                UvFace.SOUTH, UvQuad.of(16, 0, 24, 8));

        PixelData atlas = UvAtlas.bake(64, source, layout, targets);

        assertEquals(RED, atlas.pixel(0, 0));
        assertEquals(GREEN, atlas.pixel(16, 0));
    }

    @Test
    void survivesAnUnreadableSource() {
        PixelData atlas = UvAtlas.bake(16, null, UvLayout.TORSO, Map.of());
        assertEquals(16, atlas.width());
        assertEquals(CLEAR, atlas.pixel(0, 0));
    }
}
