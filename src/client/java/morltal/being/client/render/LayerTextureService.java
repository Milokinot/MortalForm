package morltal.being.client.render;

import morltal.being.MortalForm;
import morltal.being.layer.CompositeCache;
import morltal.being.layer.CompositeKey;
import morltal.being.layer.LayerCompositor;
import morltal.being.layer.LayerStack;
import morltal.being.layer.LayerTier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.util.Optional;

/**
 * Owns the composited result for a given {@code (layer stack, tier ceiling)}.
 *
 * <p>One texture per distinct stack — not per entity. Twenty villagers wearing the same
 * stack share a single composited texture and a single upload.
 *
 * <p>The cache is bounded and LRU, and eviction destroys the texture so native memory does
 * not grow without limit.
 */
public final class LayerTextureService {

    /** Roughly 128 composites at 128x128 is about 8 MB of native image memory. */
    private static final int MAX_CACHED = 128;

    private final MinecraftClient client;
    private final ResourcePixelSource pixels;
    private final CompositeCache<CompositeKey, Identifier> cache;

    public LayerTextureService(MinecraftClient client, ResourcePixelSource pixels) {
        this.client = client;
        this.pixels = pixels;
        this.cache = new CompositeCache<>(MAX_CACHED, this::release);
    }

    /**
     * @return the texture identifier for this stack at this ceiling, or empty when the
     *         stack has nothing drawable at that tier
     */
    public Optional<Identifier> textureFor(LayerStack stack, LayerTier ceiling) {
        if (stack == null || stack.isEmpty() || ceiling == null || ceiling.isOff()) {
            return Optional.empty();
        }
        CompositeKey key = CompositeKey.of(stack, ceiling);
        Optional<Identifier> hit = cache.get(key);
        if (hit.isPresent()) {
            return hit;
        }

        LayerCompositor.Composite composite = LayerCompositor.compose(stack.resolve(ceiling), pixels);
        if (composite.isEmpty()) {
            return Optional.empty();
        }

        Identifier id = register(key, composite);
        cache.put(key, id);
        return Optional.of(id);
    }

    private Identifier register(CompositeKey key, LayerCompositor.Composite composite) {
        Identifier id = MortalForm.id("composite/" + Long.toHexString(key.layerHash())
                + "/" + key.ceiling().resolution());

        NativeImage image = new NativeImage(composite.width(), composite.height(), false);
        for (int y = 0; y < composite.height(); y++) {
            for (int x = 0; x < composite.width(); x++) {
                image.setColorArgb(x, y, composite.pixel(x, y));
            }
        }

        NativeImageBackedTexture texture = new NativeImageBackedTexture(
                () -> "mortal-form composite " + Long.toHexString(key.layerHash()), image);
        client.getTextureManager().registerTexture(id, texture);
        return id;
    }

    private void release(Identifier id) {
        client.getTextureManager().destroyTexture(id);
    }

    /** Drop every composite: textures or packs changed underneath us. */
    public void invalidate() {
        cache.clear();
    }

    public int cachedCount() {
        return cache.size();
    }
}
