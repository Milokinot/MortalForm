package morltal.being.layer;

/**
 * An immutable block of ARGB pixels.
 *
 * <p>Colour layout is {@code 0xAARRGGBB} — the same order as
 * {@code NativeImage.getColorArgb}, so the Minecraft boundary is a straight copy with no
 * channel swapping.
 *
 * <p>The array is copied on construction. Compositing happens on cache misses, not per
 * frame, so the copy costs nothing worth measuring and buys immutability at the one place
 * where a shared mutable buffer would cause genuinely baffling bugs.
 */
public record PixelData(int width, int height, int[] pixels) {

    public PixelData {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("PixelData dimensions must be positive, got "
                    + width + "x" + height);
        }
        if (pixels == null) {
            throw new IllegalArgumentException("pixels is required");
        }
        if (pixels.length != width * height) {
            throw new IllegalArgumentException("Expected " + (width * height) + " pixels for "
                    + width + "x" + height + ", got " + pixels.length);
        }
        pixels = pixels.clone();
    }

    public static PixelData of(int width, int height, int[] pixels) {
        return new PixelData(width, height, pixels);
    }

    /** A single-colour block. Cheap fixture for tests and placeholders. */
    public static PixelData filled(int width, int height, int argb) {
        int[] pixels = new int[width * height];
        java.util.Arrays.fill(pixels, argb);
        return new PixelData(width, height, pixels);
    }

    public int pixel(int x, int y) {
        return pixels[y * width + x];
    }

    /**
     * The backing array, without copying. Package-private on purpose: compositing reads
     * this in tight loops and a defensive clone per layer would allocate on every composite.
     * Callers inside the package must treat it as read-only.
     */
    int[] raw() {
        return pixels;
    }

    public boolean sameSizeAs(PixelData other) {
        return width == other.width && height == other.height;
    }

    @Override
    public int[] pixels() {
        return pixels.clone();
    }

    @Override
    public String toString() {
        return "PixelData[" + width + "x" + height + "]";
    }
}
