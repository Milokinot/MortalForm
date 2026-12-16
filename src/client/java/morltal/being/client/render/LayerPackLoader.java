package morltal.being.client.render;

import morltal.being.MortalForm;
import morltal.being.layer.LayerKey;
import morltal.being.layer.LayerRegistry;
import morltal.being.tree.LayerTreeScanner;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Builds the layer registry from a folder tree instead of a manifest.
 *
 * <p>Two roots, in this order:
 *
 * <ol>
 *   <li><b>{@code assets/mortal-form/layers/**}</b> — the normalized starter pack that ships
 *       in the jar. Legal resource paths only.</li>
 *   <li><b>{@code config/mortal-form/Layers/**}</b> — a pack the author edits directly. Human
 *       folder names are allowed here ({@code [1024] Chapéus}, accents and all), because the
 *       scanner normalizes them. This one wins on a key collision.</li>
 * </ol>
 *
 * <p>The config root is scanned on every resource reload, so {@code F3+T} picks up a new PNG
 * without a relaunch. A broken folder is reported and skipped; it never empties the registry.
 */
public final class LayerPackLoader implements SimpleSynchronousResourceReloadListener {

    /** Normalized tree inside the jar. */
    public static final String RESOURCE_DIRECTORY = "layers";

    /** Human-readable tree inside the config folder, relative to it. */
    public static final String DISK_DIRECTORY = "mortal-form/Layers";

    private final Listener listener;

    public LayerPackLoader(Listener listener) {
        this.listener = listener;
    }

    @FunctionalInterface
    public interface Listener {
        void onLoaded(LayerPack pack);
    }

    @Override
    public Identifier getFabricId() {
        return MortalForm.id("layer_pack_loader");
    }

    @Override
    public void reload(ResourceManager manager) {
        List<String> problems = new ArrayList<>();

        Map<LayerKey, LayerTreeScanner.Source> byKey = new LinkedHashMap<>();
        Map<LayerKey, Map<String, Path>> diskFiles = new LinkedHashMap<>();

        for (LayerTreeScanner.Source source : scanJar(manager, problems)) {
            byKey.put(source.def().key(), source);
        }

        Path root = FabricLoader.getInstance().getConfigDir().resolve(DISK_DIRECTORY);
        for (LayerTreeScanner.Source source : scanDisk(root, problems)) {
            byKey.put(source.def().key(), source);
            Map<String, Path> variants = new LinkedHashMap<>();
            source.files().forEach((variant, relative) ->
                    variants.put(variant, root.resolve(relative)));
            diskFiles.put(source.def().key(), variants);
        }

        LayerRegistry registry;
        try {
            registry = LayerRegistry.of(byKey.values().stream().map(LayerTreeScanner.Source::def).toList());
        } catch (RuntimeException e) {
            MortalForm.LOGGER.error("Layer pack rejected, keeping it empty: {}", e.toString());
            registry = LayerRegistry.empty();
        }

        for (String problem : problems) {
            MortalForm.LOGGER.warn("Layer pack: {}", problem);
        }
        MortalForm.LOGGER.info("Layer pack: {} layer(s) from {} file(s), {} problem(s)",
                registry.size(), byKey.size(), problems.size());

        listener.onLoaded(new LayerPack(registry, diskFiles));
    }

    private static List<LayerTreeScanner.Source> scanJar(ResourceManager manager, List<String> problems) {
        Map<Identifier, ?> found = manager.findResources(
                RESOURCE_DIRECTORY, id -> id.getPath().endsWith(".png"));

        List<String> relative = new ArrayList<>(found.size());
        for (Identifier id : found.keySet()) {
            String path = id.getPath();
            relative.add(path.substring(RESOURCE_DIRECTORY.length() + 1));
        }
        relative.sort(Comparator.naturalOrder());

        LayerTreeScanner.Result result = LayerTreeScanner.scanNormalized(relative);
        problems.addAll(result.problems());
        return result.layers();
    }

    private static List<LayerTreeScanner.Source> scanDisk(Path root, List<String> problems) {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        List<String> relative = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(java.util.Locale.ROOT)
                            .endsWith(".png"))
                    .forEach(path -> relative.add(
                            root.relativize(path).toString().replace('\\', '/')));
        } catch (IOException e) {
            problems.add("Could not walk " + root + ": " + e);
            return List.of();
        }
        relative.sort(Comparator.naturalOrder());

        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(relative);
        problems.addAll(result.problems());
        return result.layers();
    }
}
