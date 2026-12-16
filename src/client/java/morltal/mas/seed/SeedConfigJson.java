package morltal.mas.seed;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import morltal.mas.IntRange;
import morltal.mas.MasSituation;
import morltal.mas.MusicCode;
import morltal.mas.Weather;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads and writes {@code mas-seeds.json}.
 *
 * <pre>{@code
 * {
 *   "tracks": ["MAS-CAV-0001"],
 *   "locations": [
 *     { "name": "main_menu", "when": { "inWorld": false }, "seed": "1" },
 *     { "name": "game_start", "when": { "inWorld": true, "worldTicks": { "max": 600 } }, "seed": "1" },
 *     { "name": "day", "when": { "inWorld": true, "night": false }, "seed": "1" },
 *     { "name": "default", "when": {}, "seed": "1" }
 *   ]
 * }
 * }</pre>
 *
 * <p>{@code "tracks"} pins the bit order: character {@code i} of every seed belongs to
 * {@code tracks[i]}. When it is absent the loader fills in the registry order.
 *
 * <p>A bad rule is skipped and reported in {@link Result#problems()}; the rest of the file
 * still loads. Only an unreadable document as a whole throws, so the caller can fall back
 * to "allow everything" in one place.
 */
public final class SeedConfigJson {

    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();
    private static final Gson COMPACT = new Gson();

    private static final Set<String> KNOWN_ROOT_KEYS = Set.of("tracks", "locations");
    private static final Set<String> KNOWN_WHEN_KEYS = Set.of(
            "inWorld", "screen", "worldTicks", "situation", "weather", "biomes", "dimension",
            "y", "light", "dayTime", "night", "inWater");

    private SeedConfigJson() {
    }

    /**
     * The outcome of parsing a config.
     *
     * @param permissions the usable rules and bit order
     * @param problems    rule-level mistakes that caused a rule to be skipped
     * @param warnings    things accepted but worth telling the player about
     */
    public record Result(MusicPermissions permissions, List<String> problems, List<String> warnings) {
        public Result {
            problems = List.copyOf(problems);
            warnings = List.copyOf(warnings);
        }
    }

    /** Serializes a config file, pretty-printed, with a trailing newline. */
    public static String toJson(List<String> trackOrder, List<LocationRule> rules) {
        JsonObject root = new JsonObject();

        JsonArray tracks = new JsonArray();
        if (trackOrder != null) {
            for (String code : trackOrder) {
                tracks.add(code);
            }
        }
        root.add("tracks", tracks);

        JsonArray locations = new JsonArray();
        if (rules != null) {
            for (LocationRule rule : rules) {
                JsonObject entry = new JsonObject();
                entry.addProperty("name", rule.name());
                entry.add("when", whenJson(rule.when()));
                entry.addProperty("seed", rule.seed().toString());
                locations.add(entry);
            }
        }
        root.add("locations", locations);

        return PRETTY.toJson(root) + "\n";
    }

    /** One-line compact rendering of a clause, used by the generated guide. */
    public static String describe(LocationWhen when) {
        return COMPACT.toJson(whenJson(when == null ? LocationWhen.ANY : when));
    }

    /**
     * @param jsonText      the file contents
     * @param fallbackOrder bit order to use when the config has no {@code "tracks"} array
     * @throws IllegalArgumentException if the document is not a JSON object, has no usable
     *                                  shape, or {@code "locations"} is not an array
     */
    public static Result parse(String jsonText, List<String> fallbackOrder) {
        if (jsonText == null || jsonText.isBlank()) {
            throw new IllegalArgumentException("seed config is empty");
        }

        JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(jsonText);
            if (parsed == null || !parsed.isJsonObject()) {
                throw new IllegalArgumentException("root must be a JSON object");
            }
            root = parsed.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("not valid JSON: " + e.getMessage(), e);
        }

        List<String> problems = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (String key : root.keySet()) {
            if (!KNOWN_ROOT_KEYS.contains(key)) {
                warnings.add("unknown top-level field '" + key + "' ignored");
            }
        }

        List<String> order = parseOrder(root, fallbackOrder, warnings);

        JsonElement locationsElement = root.get("locations");
        if (absent(locationsElement)) {
            problems.add("'locations' is missing; every track is allowed everywhere");
            return new Result(new MusicPermissions(order, List.of()), problems, warnings);
        }
        if (!locationsElement.isJsonArray()) {
            throw new IllegalArgumentException("'locations' must be an array");
        }

        List<LocationRule> rules = new ArrayList<>();
        int index = 0;
        for (JsonElement element : locationsElement.getAsJsonArray()) {
            index++;
            if (element == null || !element.isJsonObject()) {
                problems.add("location #" + index + " is not an object - skipped");
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            String rawName;
            try {
                rawName = stringOrNull(entry, "name");
            } catch (RuntimeException e) {
                problems.add("location #" + index + ": " + e.getMessage() + " - skipped");
                continue;
            }
            String label = rawName == null || rawName.isBlank() ? "location #" + index : rawName.trim();
            try {
                if (rawName == null || rawName.isBlank()) {
                    throw new IllegalArgumentException("'name' is required");
                }
                String rawSeed = stringOrNull(entry, "seed");
                if (rawSeed == null) {
                    throw new IllegalArgumentException("'seed' is required");
                }
                PlaySeed seed = PlaySeed.parse(rawSeed);

                LocationWhen when = LocationWhen.ANY;
                JsonElement whenElement = entry.get("when");
                if (!absent(whenElement)) {
                    if (!whenElement.isJsonObject()) {
                        throw new IllegalArgumentException("'when' must be an object");
                    }
                    when = parseWhen(whenElement.getAsJsonObject(), label, warnings);
                }
                rules.add(new LocationRule(label, when, seed));
            } catch (RuntimeException e) {
                problems.add(label + ": " + e.getMessage() + " - skipped");
            }
        }

        return new Result(new MusicPermissions(order, rules), problems, warnings);
    }

    private static List<String> parseOrder(JsonObject root, List<String> fallbackOrder,
                                           List<String> warnings) {
        JsonElement tracksElement = root.get("tracks");
        if (absent(tracksElement)) {
            List<String> order = new ArrayList<>();
            if (fallbackOrder != null) {
                order.addAll(fallbackOrder);
            }
            return order;
        }
        if (!tracksElement.isJsonArray()) {
            throw new IllegalArgumentException("'tracks' must be an array of music codes");
        }

        List<String> order = new ArrayList<>();
        int index = 0;
        for (JsonElement element : tracksElement.getAsJsonArray()) {
            index++;
            if (element == null || !element.isJsonPrimitive()
                    || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("'tracks[" + (index - 1) + "]' must be a string");
            }
            String code = element.getAsString().trim();
            order.add(code);
            if (!MusicCode.isValid(code)) {
                warnings.add("tracks[" + (index - 1) + "]: '" + code + "' is not a valid music code");
            }
        }
        return order;
    }

    private static LocationWhen parseWhen(JsonObject when, String label, List<String> warnings) {
        for (String key : when.keySet()) {
            if (!KNOWN_WHEN_KEYS.contains(key)) {
                warnings.add(label + ": unknown condition '" + key + "' ignored");
            }
        }
        return new LocationWhen(
                boolOrNull(when, "inWorld"),
                boolOrNull(when, "screen"),
                rangeOrNull(when, "worldTicks"),
                enumList(when, "situation", MasSituation.class),
                enumList(when, "weather", Weather.class),
                stringList(when, "biomes"),
                stringList(when, "dimension"),
                rangeOrNull(when, "y"),
                rangeOrNull(when, "light"),
                rangeOrNull(when, "dayTime"),
                boolOrNull(when, "night"),
                boolOrNull(when, "inWater")
        );
    }

    private static JsonObject whenJson(LocationWhen when) {
        JsonObject out = new JsonObject();
        if (when.inWorld() != null) {
            out.addProperty("inWorld", when.inWorld());
        }
        if (when.screen() != null) {
            out.addProperty("screen", when.screen());
        }
        addRange(out, "worldTicks", when.worldTicks());
        addEnumList(out, "situation", when.situations());
        addEnumList(out, "weather", when.weather());
        addStrings(out, "biomes", when.biomes());
        addStrings(out, "dimension", when.dimensions());
        addRange(out, "y", when.y());
        addRange(out, "light", when.light());
        addRange(out, "dayTime", when.dayTime());
        if (when.night() != null) {
            out.addProperty("night", when.night());
        }
        if (when.inWater() != null) {
            out.addProperty("inWater", when.inWater());
        }
        return out;
    }

    private static void addRange(JsonObject out, String key, IntRange range) {
        if (range == null || range.isUnbounded()) {
            return;
        }
        if (range.min() == range.max()) {
            out.addProperty(key, range.min());
            return;
        }
        JsonObject object = new JsonObject();
        if (range.min() != Integer.MIN_VALUE) {
            object.addProperty("min", range.min());
        }
        if (range.max() != Integer.MAX_VALUE) {
            object.addProperty("max", range.max());
        }
        out.add(key, object);
    }

    private static <E extends Enum<E>> void addEnumList(JsonObject out, String key, List<E> values) {
        if (values.isEmpty()) {
            return;
        }
        JsonArray array = new JsonArray();
        for (E value : values) {
            array.add(value.name());
        }
        out.add(key, array);
    }

    private static void addStrings(JsonObject out, String key, List<String> values) {
        if (values.isEmpty()) {
            return;
        }
        JsonArray array = new JsonArray();
        for (String value : values) {
            array.add(value);
        }
        out.add(key, array);
    }

    private static boolean absent(JsonElement element) {
        return element == null || element.isJsonNull();
    }

    private static String stringOrNull(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (absent(element)) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("'" + key + "' must be a string");
        }
        return element.getAsString();
    }

    private static Boolean boolOrNull(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (absent(element)) {
            return null;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("'" + key + "' must be true or false");
        }
        return element.getAsBoolean();
    }

    private static String[] requireStrings(JsonElement element, String key) {
        List<String> values = new ArrayList<>();
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            values.add(element.getAsString());
        } else if (element.isJsonArray()) {
            for (JsonElement item : element.getAsJsonArray()) {
                if (item == null || !item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("'" + key + "' must contain only strings");
                }
                values.add(item.getAsString());
            }
        } else {
            throw new IllegalArgumentException("'" + key + "' must be a string or an array of strings");
        }
        return values.toArray(new String[0]);
    }

    private static List<String> stringList(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (absent(element)) {
            return List.of();
        }
        String[] raw = requireStrings(element, key);
        List<String> values = new ArrayList<>(raw.length);
        for (String value : raw) {
            values.add(value);
        }
        return values;
    }

    private static <E extends Enum<E>> List<E> enumList(JsonObject json, String key, Class<E> type) {
        JsonElement element = json.get(key);
        if (absent(element)) {
            return List.of();
        }
        String[] raw = requireStrings(element, key);
        List<E> values = new ArrayList<>(raw.length);
        for (String entry : raw) {
            String name = entry.trim().toUpperCase(Locale.ROOT);
            try {
                values.add(Enum.valueOf(type, name));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown " + key + " value '" + entry + "'");
            }
        }
        return values;
    }

    private static IntRange rangeOrNull(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (absent(element)) {
            return null;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return IntRange.of(element.getAsInt());
        }
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException("'" + key + "' must be a number or a { \"min\", \"max\" } range");
        }
        JsonObject range = element.getAsJsonObject();
        Integer min = firstInt(range, key, "min", "from");
        Integer max = firstInt(range, key, "max", "to");
        if (min == null && max == null) {
            throw new IllegalArgumentException("'" + key + "' range needs 'min' or 'max'");
        }
        return new IntRange(min == null ? Integer.MIN_VALUE : min,
                max == null ? Integer.MAX_VALUE : max);
    }

    private static Integer firstInt(JsonObject range, String key, String... fields) {
        for (String field : fields) {
            JsonElement element = range.get(field);
            if (absent(element)) {
                continue;
            }
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("'" + key + "." + field + "' must be a number");
            }
            return element.getAsInt();
        }
        return null;
    }
}
