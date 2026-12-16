package morltal.mas.registry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import morltal.being.MortalForm;
import morltal.mas.TrackDescriptor;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Loads MAS track descriptors from {@code assets/mortal-form/mas/tracks/*.json}.
 *
 * <p>Runs on every resource reload, so a resource pack can add tracks without a restart.
 *
 * <p>A malformed descriptor is logged and skipped, never fatal: one bad JSON file must not
 * cost the player their music for the session. The rest of the pack still loads, and the
 * log names the file so it can be fixed.
 *
 * <p>Files are processed in sorted identifier order, so the registry is byte-identical
 * across machines regardless of filesystem iteration order.
 */
public final class TrackRegistryLoader implements SimpleSynchronousResourceReloadListener {

    public static final String DIRECTORY = "mas/tracks";

    private final Consumer<List<TrackDescriptor>> sink;

    public TrackRegistryLoader(Consumer<List<TrackDescriptor>> sink) {
        this.sink = sink;
    }

    @Override
    public Identifier getFabricId() {
        return MortalForm.id("mas_track_registry");
    }

    @Override
    public void reload(ResourceManager manager) {
        Map<Identifier, Resource> found = manager.findResources(
                DIRECTORY, id -> id.getPath().endsWith(".json"));

        List<Identifier> ids = new ArrayList<>(found.keySet());
        ids.sort(Comparator.comparing(Identifier::toString));

        List<TrackDescriptor> loaded = new ArrayList<>(ids.size());
        int failed = 0;

        for (Identifier id : ids) {
            try (Reader reader = found.get(id).getReader()) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                loaded.add(TrackDescriptorJson.parse(json));
            } catch (IOException e) {
                failed++;
                MortalForm.LOGGER.warn("Could not read MAS descriptor {}: {}", id, e.toString());
            } catch (RuntimeException e) {
                failed++;
                MortalForm.LOGGER.warn("Skipping invalid MAS descriptor {}: {}", id, e.getMessage());
            }
        }

        loaded.sort(Comparator.comparing(TrackDescriptor::code));

        if (failed > 0) {
            MortalForm.LOGGER.warn("MAS loaded {} track(s), skipped {}", loaded.size(), failed);
        }
        sink.accept(List.copyOf(loaded));
    }
}
