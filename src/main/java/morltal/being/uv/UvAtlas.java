package morltal.being.uv;

import morltal.being.layer.PixelData;

import java.util.Map;

/**
 * Paints one texture's pixels into the UV rectangles of another.
 *
 * <p>This is the whole "UV texture adder" in one function: given a source atlas (a player's
 * skin), a layout saying which source rectangles matter, and the model's own UV rectangles,
 * produce a texture the model can wear.
 *
 * <p>Why an intermediate texture instead of sampling the skin at render time: a model's UVs
 * are baked into its vertices. There is no per-frame hook to remap them. Baking a small atlas
 * once per (skin, layout) turns a per-frame problem into a one-time copy, and the render path
 * stays a texture bind.
 *
 * <p>Resampling is nearest-neighbour only. A breast face is smaller than the torso face it
 * reads from, so detail is dropped, never invented — smoothing here would produce a pixel
 * grid that does not match anything else in the world.
 */
public final class UvAtlas {

    private UvAtlas() {
    }

    /**
     * Copies {@code layout}'s source rectangles into {@code targets}, producing a fresh atlas.
     *
     * @param size    atlas side in pixels, normally 64
     * @param source  the pixels to read from, normally the player's skin
     * @param layout  which source rectangle feeds which face
     * @param targets the model's rectangles, one per face. Faces missing from either side are
     *                left transparent.
     */
    public static PixelData bake(int size, PixelData source, UvLayout layout,
                                 Map<UvFace, UvQuad> targets) {
        if (size <= 0) {
            throw new IllegalArgumentException("Atlas size must be positive: " + size);
        }
        if (source == null || layout == null || targets == null) {
            return PixelData.filled(size, size, 0);
        }

        int[] out = new int[size * size];
        for (Map.Entry<UvFace, UvQuad> entry : targets.entrySet()) {
            UvQuad target = entry.getValue();
            UvQuad from = layout.get(entry.getKey());
            if (target == null || from == null) {
                continue;
            }
            blit(source, from, out, size, target);
        }
        return PixelData.of(size, size, out);
    }

    private static void blit(PixelData source, UvQuad from, int[] out, int size, UvQuad target) {
        int targetWidth = target.width();
        int targetHeight = target.height();
        for (int row = 0; row < targetHeight; row++) {
            int y = target.y1() + row;
            if (y < 0 || y >= size) {
                continue;
            }
            int sourceY = from.sourceY(row, targetHeight);
            if (sourceY < 0 || sourceY >= source.height()) {
                continue;
            }
            for (int column = 0; column < targetWidth; column++) {
                int x = target.x1() + column;
                if (x < 0 || x >= size) {
                    continue;
                }
                int sourceX = from.sourceX(column, targetWidth);
                if (sourceX < 0 || sourceX >= source.width()) {
                    continue;
                }
                out[y * size + x] = source.pixel(sourceX, sourceY);
            }
        }
    }
}
