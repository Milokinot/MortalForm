package morltal.being.client.render;

import morltal.being.MortalForm;
import morltal.being.layer.DrawOp;
import morltal.being.layer.LayerStack;
import morltal.being.layer.LayerTier;
import morltal.being.layer.PixelData;
import morltal.being.layer.PixelSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Loads a layer's PNG and hands back ARGB pixels.
 *
 * <p>Two places a file can come from, and the caller never needs to know which:
 *
 * <ul>
 *   <li>the jar, at {@code assets/mortal-form/layers/<key path>/<variant>.png};</li>
 *   <li>the config pack, at whatever path the scanner recorded — human folder names and all.</li>
 * </ul>
 *
 * <p>Every texture is checked for the one size the system supports. A 32x32 or 128x128 PNG is
 * logged and skipped, never resampled: resampling would hide the author's mistake until it
 * showed up as a blurry skin.
 *
 * <p>Converted at the boundary: {@code NativeImage} stores ABGR internally, and
 * {@code getColorArgb} converts per pixel. Missing textures are cached as "absent" so an
 * incomplete pack does not cause a resource lookup every recomposite.
 */
public final class ResourcePixelSource implements PixelSource {

    /** The only texture size a layer may be. */
    public static final int TEXTURE_SIZE = 64;

    /** Sentinel for "we looked and there is nothing there". */
    private static final PixelData ABSENT = PixelData.filled(1, 1, 0);

    private final MinecraftClient client;
    private final Map<String, PixelData> cache = new HashMap<>();
    private final Map<String, Path> files = new HashMap<>();
    private String namespace = MortalForm.MOD_ID;

    public ResourcePixelSource(MinecraftClient client) {
        this.client = client;
    }

    /** Installs the pack's on-disk files. Keyed by layer path then variant. */
    public void setPack(LayerPack pack) {
        files.clear();
        if (pack != null) {
            pack.files().forEach((key, variants) ->
                    variants.forEach((variant, path) ->
                            files.put(key.path() + "/" + variant, path)));
        }
        cache.clear();
    }

    public void setNamespace(String namespace) {
        this.namespace = namespace;
        cache.clear();
    }

    /** Call on resource reload: any texture may have changed or disappeared. */
    public void invalidate() {
        cache.clear();
    }

    @Override
    public PixelData load(DrawOp op) {
        String cacheKey = op.key().path() + "/" + op.variant();
        PixelData cached = cache.get(cacheKey);
        if (cached != null) {
            return cached == ABSENT ? null : cached;
        }
        PixelData loaded = read(cacheKey, op);
        cache.put(cacheKey, loaded == null ? ABSENT : loaded);
        return loaded;
    }

    /** {@code mortal-form:layers/<key path>/<variant>.png} */
    public Identifier textureId(DrawOp op) {
        return Identifier.of(namespace, "layers/" + op.key().path() + "/" + op.variant() + ".png");
    }

    private PixelData read(String cacheKey, DrawOp op) {
        Path file = files.get(cacheKey);
        if (file != null) {
            return readFile(file);
        }
        return readResource(textureId(op));
    }

    private PixelData readFile(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return read(in, file.toString());
        } catch (Exception e) {
            MortalForm.LOGGER.warn("Could not read layer texture {}: {}", file, e.toString());
            return null;
        }
    }

    private PixelData readResource(Identifier id) {
        if (client.getResourceManager() == null) {
            return null;
        }
        Optional<Resource> resource = client.getResourceManager().getResource(id);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream in = resource.get().getInputStream()) {
            return read(in, id.toString());
        } catch (Exception e) {
            MortalForm.LOGGER.warn("Could not read layer texture {}: {}", id, e.toString());
            return null;
        }
    }

    private PixelData read(InputStream in, String source) throws java.io.IOException {
        try (NativeImage image = NativeImage.read(in)) {
            int width = image.getWidth();
            int height = image.getHeight();
            if (width != TEXTURE_SIZE || height != TEXTURE_SIZE) {
                MortalForm.LOGGER.warn("Rejected layer texture {}: {}x{}, expected {}x{}",
                        source, width, height, TEXTURE_SIZE, TEXTURE_SIZE);
                return null;
            }
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    // getColorArgb already converts the image's internal ABGR to ARGB.
                    pixels[y * width + x] = image.getColorArgb(x, y);
                }
            }
            return PixelData.of(width, height, pixels);
        }
    }

    /**
     * Convenience: resolve a stack and report how many layers would draw at that ceiling.
     * Used by the hub and by logging, not by the render path.
     */
    public int countDrawable(LayerStack stack, LayerTier ceiling) {
        int drawn = 0;
        for (DrawOp op : stack.resolve(ceiling)) {
            if (load(op) != null) {
                drawn++;
            }
        }
        return drawn;
    }
}
