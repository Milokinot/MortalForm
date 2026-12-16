package morltal.being.layer;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a resolved {@link DrawOp} list into one ARGB image.
 *
 * <p>Rules, in order:
 * <ol>
 *   <li>Canvas size is the largest layer in the stack — the ceiling tier's dimensions.
 *       Layers that shipped at a lower tier are scaled up nearest-neighbour to fit. That is
 *       the one place upscaling happens, and it happens only because compositing several
 *       resolutions into one image leaves no alternative.</li>
 *   <li>Layers blend source-over, bottom to top, in the order given. The order is already
 *       decided by {@link LayerStack#resolve}; this class never reorders anything.</li>
 *   <li>A layer with no pixels is skipped, not fatal. A pack is allowed to be incomplete.</li>
 * </ol>
 *
 * <p>Everything here is pure: no GL, no Minecraft, no allocation beyond the output buffer.
 */
public final class LayerCompositor {

    private LayerCompositor() {
    }

    /**
     * The result of compositing.
     *
     * @param width       canvas width, or 0 when empty
     * @param height      canvas height, or 0 when empty
     * @param pixels      ARGB pixels, length {@code width * height}
     * @param layersDrawn how many layers actually contributed pixels
     */
    public record Composite(int width, int height, int[] pixels, int layersDrawn) {

        public static final Composite EMPTY = new Composite(0, 0, new int[0], 0);

        public Composite {
            if (width < 0 || height < 0) {
                throw new IllegalArgumentException("Composite dimensions cannot be negative");
            }
            if (pixels == null || pixels.length != width * height) {
                throw new IllegalArgumentException("Composite pixel count does not match "
                        + width + "x" + height);
            }
        }

        public boolean isEmpty() {
            return layersDrawn == 0;
        }

        public int pixel(int x, int y) {
            return pixels[y * width + x];
        }
    }

    /**
     * Composites {@code ops} using pixels from {@code source}.
     *
     * @return the composite, or {@link Composite#EMPTY} when no layer produced pixels
     */
    public static Composite compose(List<DrawOp> ops, PixelSource source) {
        if (ops == null || ops.isEmpty() || source == null) {
            return Composite.EMPTY;
        }

        List<PixelData> layers = new ArrayList<>(ops.size());
        int canvasWidth = 0;
        int canvasHeight = 0;
        for (DrawOp op : ops) {
            PixelData data = source.load(op);
            if (data == null) {
                continue;
            }
            layers.add(data);
            if (data.width() > canvasWidth) {
                canvasWidth = data.width();
            }
            if (data.height() > canvasHeight) {
                canvasHeight = data.height();
            }
        }
        if (layers.isEmpty()) {
            return Composite.EMPTY;
        }

        int[] canvas = new int[canvasWidth * canvasHeight];
        for (PixelData layer : layers) {
            drawScaled(canvas, canvasWidth, canvasHeight, layer);
        }
        return new Composite(canvasWidth, canvasHeight, canvas, layers.size());
    }

    /** Convenience overload for callers that already have the pixels in order. */
    public static Composite composePixels(List<PixelData> layers) {
        if (layers == null || layers.isEmpty()) {
            return Composite.EMPTY;
        }
        int canvasWidth = 0;
        int canvasHeight = 0;
        for (PixelData layer : layers) {
            canvasWidth = Math.max(canvasWidth, layer.width());
            canvasHeight = Math.max(canvasHeight, layer.height());
        }
        int[] canvas = new int[canvasWidth * canvasHeight];
        for (PixelData layer : layers) {
            drawScaled(canvas, canvasWidth, canvasHeight, layer);
        }
        return new Composite(canvasWidth, canvasHeight, canvas, layers.size());
    }

    private static void drawScaled(int[] canvas, int canvasWidth, int canvasHeight, PixelData layer) {
        int sw = layer.width();
        int sh = layer.height();
        int[] source = layer.raw();
        if (sw == canvasWidth && sh == canvasHeight) {
            for (int i = 0; i < canvas.length; i++) {
                canvas[i] = blend(canvas[i], source[i]);
            }
            return;
        }
        // Nearest-neighbour: tiers are powers of two, so this is an exact integer scale
        // whenever the canvas and the layer share a base resolution.
        for (int y = 0; y < canvasHeight; y++) {
            int sy = (int) ((long) y * sh / canvasHeight);
            int rowOffset = y * canvasWidth;
            int srcRow = sy * sw;
            for (int x = 0; x < canvasWidth; x++) {
                int sx = (int) ((long) x * sw / canvasWidth);
                int index = rowOffset + x;
                canvas[index] = blend(canvas[index], source[srcRow + sx]);
            }
        }
    }

    /**
     * Source-over compositing of two non-premultiplied ARGB pixels.
     *
     * <p>{@code src} over {@code dst}. Fully transparent sources leave the destination
     * untouched; fully opaque sources replace it outright. The result is clamped, never
     * wrapped — an overflowed channel must not turn a bright pixel black.
     */
    public static int blend(int dst, int src) {
        int sa = (src >>> 24) & 0xFF;
        if (sa == 0) {
            return dst;
        }
        if (sa == 255) {
            return src;
        }
        int da = (dst >>> 24) & 0xFF;
        int inv = 255 - sa;
        int outA = sa + (da * inv) / 255;
        if (outA == 0) {
            return 0;
        }

        int sr = (src >>> 16) & 0xFF;
        int sg = (src >>> 8) & 0xFF;
        int sb = src & 0xFF;
        int dr = (dst >>> 16) & 0xFF;
        int dg = (dst >>> 8) & 0xFF;
        int db = dst & 0xFF;

        int outR = clamp((sr * sa + dr * da * inv / 255) / outA);
        int outG = clamp((sg * sa + dg * da * inv / 255) / outA);
        int outB = clamp((sb * sa + db * da * inv / 255) / outA);

        return (outA << 24) | (outR << 16) | (outG << 8) | outB;
    }

    private static int clamp(int channel) {
        return channel < 0 ? 0 : Math.min(channel, 255);
    }
}
