package morltal.being.layer;

/**
 * Supplies the pixels for one resolved layer.
 *
 * <p>Returns {@code null} when a layer has no texture for the tier it resolved to. That is
 * an expected condition — a pack can be incomplete — and the compositor skips it rather
 * than failing the whole stack.
 *
 * <p>Deliberately not aware of Minecraft: the renderer adapts PNG loading to this, which is
 * what lets the compositing rules be unit tested without a game.
 */
@FunctionalInterface
public interface PixelSource {

    /** @return the pixels, or {@code null} if this layer has none at that tier */
    PixelData load(DrawOp op);

    /** A source that provides nothing. Useful for tests and for disabled packs. */
    static PixelSource empty() {
        return op -> null;
    }
}
