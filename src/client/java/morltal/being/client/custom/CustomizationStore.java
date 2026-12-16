package morltal.being.client.custom;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import morltal.being.MortalForm;
import morltal.being.breast.BreastShape;
import morltal.being.custom.Gender;
import morltal.being.uv.UvPreset;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads and writes {@code config/mortal-form-client.json}.
 *
 * <p>Client-side on purpose. The model you see on your own screen is a client concern until
 * server sync lands; putting it in the world save would make it vanish on multiplayer and
 * putting it on the server would mean a packet round-trip to change arm width. The file is
 * small, human-editable, and a malformed one falls back to defaults with a warning instead
 * of failing the launch.
 *
 * <p>Every numeric field is clamped by {@link BreastShape}, not validated here: a config that
 * says {@code "size": 9} still loads, and the panel shows the clamped value so the mistake is
 * visible instead of fatal.
 */
public final class CustomizationStore {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "mortal-form-client.json";

    private final Path file;
    private Customization current;

    /**
     * Set when {@link #current} differs from what is on disk.
     *
     * <p>Dragging a slider changes the shape many times a second, and writing the file on every
     * one of those changes is a lot of disk traffic to record a number the user is still moving.
     * The in-memory value is always authoritative for rendering; this only tracks whether the
     * file is behind.
     */
    private boolean dirty;

    public CustomizationStore() {
        this(FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME));
    }

    public CustomizationStore(Path file) {
        this.file = file;
        this.current = load();
    }

    public Customization get() {
        return current;
    }

    public void set(Customization next) {
        if (next == null || next.equals(current)) {
            return;
        }
        this.current = next;
        this.dirty = true;
    }

    /** Writes pending changes to disk, if any. Cheap when nothing changed. */
    public void flush() {
        if (!dirty) {
            return;
        }
        dirty = false;
        save();
    }

    public void toggleGender() {
        set(current.withGender(current.gender().other()));
    }

    public void toggleBreast() {
        set(current.withBreastEnabled(!current.breastEnabled()));
    }

    public void togglePhysics() {
        set(current.withPhysics(!current.physics()));
    }

    public void cycleUvPreset() {
        set(current.withUvPreset(current.uvPreset().next()));
    }

    public void setShape(BreastShape shape) {
        set(current.withShape(shape));
    }

    public Path file() {
        return file;
    }

    private Customization load() {
        if (!Files.exists(file)) {
            return Customization.DEFAULT;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            Gender gender = Gender.parse(json.has("gender") ? json.get("gender").getAsString() : null);
            boolean breast = !json.has("breast") || json.get("breast").getAsBoolean();
            boolean physics = !json.has("physics") || json.get("physics").getAsBoolean();
            UvPreset preset = UvPreset.parse(json.has("uv") ? json.get("uv").getAsString() : null);

            BreastShape shape = BreastShape.DEFAULT;
            if (json.has("shape") && json.get("shape").isJsonObject()) {
                JsonObject raw = json.getAsJsonObject("shape");
                shape = new BreastShape(
                        number(raw, "size", BreastShape.DEFAULT.size()),
                        number(raw, "separation", BreastShape.DEFAULT.separation()),
                        number(raw, "height", BreastShape.DEFAULT.height()),
                        number(raw, "depth", BreastShape.DEFAULT.depth()),
                        number(raw, "cleavage", BreastShape.DEFAULT.cleavage()));
            }
            return new Customization(gender, breast, shape, physics, preset);
        } catch (IOException | RuntimeException e) {
            MortalForm.LOGGER.warn("Could not read {}: {} - using defaults", file, e.toString());
            return Customization.DEFAULT;
        }
    }

    private static double number(JsonObject json, String key, double fallback) {
        if (!json.has(key) || !json.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return json.get(key).getAsDouble();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private void save() {
        JsonObject json = new JsonObject();
        json.addProperty("gender", current.gender().name().toLowerCase(java.util.Locale.ROOT));
        json.addProperty("breast", current.breastEnabled());
        json.addProperty("physics", current.physics());
        json.addProperty("uv", current.uvPreset().id());

        JsonObject shape = new JsonObject();
        shape.addProperty("size", round(current.shape().size()));
        shape.addProperty("separation", round(current.shape().separation()));
        shape.addProperty("height", round(current.shape().height()));
        shape.addProperty("depth", round(current.shape().depth()));
        shape.addProperty("cleavage", round(current.shape().cleavage()));
        json.add("shape", shape);

        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file)) {
                GSON.toJson(json, writer);
            }
        } catch (IOException e) {
            MortalForm.LOGGER.warn("Could not write {}: {}", file, e.toString());
        }
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
