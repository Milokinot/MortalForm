package morltal.mas.registry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import morltal.mas.DoubleRange;
import morltal.mas.IntRange;
import morltal.mas.MasSituation;
import morltal.mas.MusicCode;
import morltal.mas.TrackConditions;
import morltal.mas.TrackDescriptor;
import morltal.mas.Weather;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parses a track descriptor from its JSON sidecar.
 *
 * <pre>{@code
 * {
 *   "code": "MAS-CAV-0012",
 *   "title": "Deep Stone",
 *   "author": "",
 *   "lengthTicks": 3680,
 *   "loop": false,
 *   "fadeInTicks": 40,
 *   "fadeOutTicks": 80,
 *   "volume": 0.7,
 *   "priority": 10,
 *   "weight": 1.0,
 *   "conditions": {
 *     "dimension": ["minecraft:overworld"],
 *     "biomes": ["#minecraft:is_forest"],
 *     "y":  { "max": 40 },
 *     "light": { "max": 4 },
 *     "dayTime": { "from": 13000, "to": 23000 },
 *     "weather": ["rain", "thunder"],
 *     "situation": ["MINING", "IDLE"],
 *     "speed": { "min": 0.15 },
 *     "health": { "max": 0.3 }
 *   }
 * }
 * }</pre>
 *
 * <p>Ranges accept {@code min}/{@code max} or {@code from}/{@code to}, or a bare number for
 * an exact value. Anything omitted is unconstrained.
 */
public final class TrackDescriptorJson {

    private TrackDescriptorJson() {
    }

    public static TrackDescriptor parse(JsonObject json) {
        if (json == null) {
            throw new IllegalArgumentException("Track descriptor is null");
        }
        String rawCode = stringOr(json, "code", null);
        try {
            return parseUnchecked(json);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid track descriptor '" + rawCode + "': " + e.getMessage(), e);
        }
    }

    private static TrackDescriptor parseUnchecked(JsonObject json) {
        String rawCode = stringOr(json, "code", null);
        if (rawCode == null || rawCode.isBlank()) {
            throw new IllegalArgumentException("'code' is required");
        }
        MusicCode code = MusicCode.parse(rawCode.trim());

        return new TrackDescriptor(
                code,
                stringOr(json, "title", code.format()),
                stringOr(json, "author", ""),
                intOr(json, "lengthTicks", 20 * 120),
                boolOr(json, "loop", false),
                intOr(json, "fadeInTicks", 40),
                intOr(json, "fadeOutTicks", 80),
                (float) doubleOr(json, "volume", 0.7),
                intOr(json, "priority", 0),
                doubleOr(json, "weight", 1.0),
                parseConditions(json.getAsJsonObject("conditions")),
                stringOr(json, "contentHash", "")
        );
    }

    private static TrackConditions parseConditions(JsonObject conditions) {
        if (conditions == null) {
            return TrackConditions.ANY;
        }
        return new TrackConditions(
                stringList(conditions, "dimension"),
                stringList(conditions, "biomes"),
                intRange(conditions.get("y")),
                intRange(conditions.get("light")),
                intRange(conditions.get("dayTime")),
                enumList(conditions, "weather", Weather.class),
                enumList(conditions, "situation", MasSituation.class),
                doubleRange(conditions.get("speed")),
                doubleRange(conditions.get("health"))
        );
    }

    private static IntRange intRange(JsonElement element) {
        if (absent(element)) {
            return null;
        }
        if (element.isJsonPrimitive()) {
            return IntRange.of(element.getAsInt());
        }
        JsonObject range = element.getAsJsonObject();
        Integer min = firstInt(range, "min", "from");
        Integer max = firstInt(range, "max", "to");
        return new IntRange(min == null ? Integer.MIN_VALUE : min, max == null ? Integer.MAX_VALUE : max);
    }

    private static DoubleRange doubleRange(JsonElement element) {
        if (absent(element)) {
            return null;
        }
        if (element.isJsonPrimitive()) {
            return DoubleRange.of(element.getAsDouble());
        }
        JsonObject range = element.getAsJsonObject();
        Double min = firstDouble(range, "min", "from");
        Double max = firstDouble(range, "max", "to");
        return new DoubleRange(
                min == null ? Double.NEGATIVE_INFINITY : min,
                max == null ? Double.POSITIVE_INFINITY : max);
    }

    private static boolean absent(JsonElement element) {
        return element == null || element.isJsonNull();
    }

    private static Integer firstInt(JsonObject json, String... fields) {
        for (String field : fields) {
            JsonElement element = json.get(field);
            if (!absent(element)) {
                return element.getAsInt();
            }
        }
        return null;
    }

    private static Double firstDouble(JsonObject json, String... fields) {
        for (String field : fields) {
            JsonElement element = json.get(field);
            if (!absent(element)) {
                return element.getAsDouble();
            }
        }
        return null;
    }

    private static List<String> stringList(JsonObject json, String field) {
        JsonElement element = json.get(field);
        if (absent(element) || !element.isJsonArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            values.add(entry.getAsString());
        }
        return values;
    }

    private static <E extends Enum<E>> List<E> enumList(JsonObject json, String field, Class<E> type) {
        JsonElement element = json.get(field);
        if (absent(element) || !element.isJsonArray()) {
            return List.of();
        }
        JsonArray array = element.getAsJsonArray();
        List<E> values = new ArrayList<>(array.size());
        for (JsonElement entry : array) {
            String name = entry.getAsString().trim().toUpperCase(Locale.ROOT);
            try {
                values.add(Enum.valueOf(type, name));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown " + field + " value '" + name + "'");
            }
        }
        return values;
    }

    private static String stringOr(JsonObject json, String field, String fallback) {
        JsonElement element = json.get(field);
        return absent(element) ? fallback : element.getAsString();
    }

    private static int intOr(JsonObject json, String field, int fallback) {
        JsonElement element = json.get(field);
        return absent(element) ? fallback : element.getAsInt();
    }

    private static double doubleOr(JsonObject json, String field, double fallback) {
        JsonElement element = json.get(field);
        return absent(element) ? fallback : element.getAsDouble();
    }

    private static boolean boolOr(JsonObject json, String field, boolean fallback) {
        JsonElement element = json.get(field);
        return absent(element) ? fallback : element.getAsBoolean();
    }
}
