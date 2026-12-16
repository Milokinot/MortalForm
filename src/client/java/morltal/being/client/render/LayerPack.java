package morltal.being.client.render;

import morltal.being.layer.LayerKey;
import morltal.being.layer.LayerRegistry;

import java.nio.file.Path;
import java.util.Map;

/**
 * Everything the client needs from one pack scan: what exists, in what order, and where the
 * pixels live.
 *
 * <p>Two sources feed it. The jar ships a normalized starter pack under
 * {@code assets/mortal-form/layers/}; the config folder can carry a human-readable pack under
 * {@code config/mortal-form/Layers/}. The config pack wins on a key collision, which is what
 * makes "drop a folder in and see it" work without rebuilding the mod.
 *
 * <p>{@link #files} is only populated for the config pack: those PNGs are not resources, so
 * the resource manager cannot see them and the pixel source has to read them off disk.
 */
public record LayerPack(LayerRegistry registry, Map<LayerKey, Map<String, Path>> files) {

    public LayerPack {
        if (registry == null) {
            throw new IllegalArgumentException("registry is required");
        }
        files = Map.copyOf(files);
    }

    public static LayerPack empty() {
        return new LayerPack(LayerRegistry.empty(), Map.of());
    }

    /** The on-disk file for one variant, or {@code null} when it comes from the jar. */
    public Path file(LayerKey key, String variant) {
        Map<String, Path> variants = files.get(key);
        return variants == null ? null : variants.get(variant);
    }
}
