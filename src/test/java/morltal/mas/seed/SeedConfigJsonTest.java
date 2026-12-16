package morltal.mas.seed;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import morltal.mas.IntRange;
import morltal.mas.MasSituation;
import morltal.mas.MusicCode;
import morltal.mas.Weather;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SeedConfigJsonTest {

    private static final List<String> TRACKS = List.of("MAS-AMB-0001", "MAS-CAV-0001");

    @Test
    void defaultConfigRoundTrips() {
        String json = SeedConfigJson.toJson(TRACKS, LocationRule.defaults(TRACKS.size()));
        assertTrue(json.contains("\"tracks\""));
        assertTrue(json.contains("\"MAS-CAV-0001\""));
        assertTrue(json.contains("\"seed\": \"11\""));

        SeedConfigJson.Result result = SeedConfigJson.parse(json, List.of());
        assertTrue(result.problems().isEmpty(), result.problems().toString());
        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
        assertEquals(TRACKS, result.permissions().trackOrder());
        assertEquals(13, result.permissions().rules().size());

        LocationRule first = result.permissions().rules().get(0);
        assertEquals("main_menu", first.name());
        assertEquals(PlaySeed.parse("11"), first.seed());
        assertEquals(first.name(), result.permissions()
                .active(LocationState.outOfWorld(true), null).orElseThrow().name());
    }

    @Test
    void customRulesParseAllConditionKinds() {
        String json = """
                {
                  "tracks": ["MAS-AMB-0001", "MAS-AMB-0002"],
                  "locations": [
                    { "name": "bedtime",
                      "when": { "inWorld": true, "night": true, "situation": ["sleeping"] },
                      "seed": "10" },
                    { "name": "forest",
                      "when": { "biomes": ["#minecraft:is_forest"], "y": { "max": 80 }, "light": 0 },
                      "seed": "01" },
                    { "name": "nether",
                      "when": { "dimension": "minecraft:the_nether", "weather": "clear",
                                "dayTime": { "from": 1000, "to": 2000 }, "screen": false,
                                "worldTicks": 5, "inWater": false },
                      "seed": "1 1" }
                  ]
                }
                """;
        SeedConfigJson.Result result = SeedConfigJson.parse(json, List.of());
        assertTrue(result.problems().isEmpty(), result.problems().toString());
        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
        assertEquals(List.of("MAS-AMB-0001", "MAS-AMB-0002"), result.permissions().trackOrder());

        List<LocationRule> rules = result.permissions().rules();
        assertEquals(3, rules.size());

        LocationRule bedtime = rules.get(0);
        assertEquals("bedtime", bedtime.name());
        assertEquals(List.of(MasSituation.SLEEPING), bedtime.when().situations());
        assertEquals(Boolean.TRUE, bedtime.when().night());
        assertEquals(PlaySeed.parse("10"), bedtime.seed());

        LocationRule forest = rules.get(1);
        assertEquals(List.of("#minecraft:is_forest"), forest.when().biomes());
        assertEquals(IntRange.atMost(80), forest.when().y());
        assertEquals(IntRange.of(0), forest.when().light());
        assertEquals("01", forest.seed().toString());

        LocationRule nether = rules.get(2);
        assertEquals(List.of("minecraft:the_nether"), nether.when().dimensions());
        assertEquals(List.of(Weather.CLEAR), nether.when().weather());
        assertEquals(IntRange.between(1000, 2000), nether.when().dayTime());
        assertEquals(Boolean.FALSE, nether.when().screen());
        assertEquals(IntRange.of(5), nether.when().worldTicks());
        assertEquals(Boolean.FALSE, nether.when().inWater());
        assertEquals("11", nether.seed().toString());

        // bit 0 belongs to MAS-AMB-0001, bit 1 to MAS-AMB-0002
        assertTrue(result.permissions().allows(bedtime, MusicCode.parse("MAS-AMB-0001")));
        assertFalse(result.permissions().allows(bedtime, MusicCode.parse("MAS-AMB-0002")));
    }

    @Test
    void badRulesAreSkippedAndReported() {
        String json = """
                {
                  "tracks": ["MAS-AMB-0001"],
                  "locations": [
                    { "name": "typo_seed", "when": {}, "seed": "10x" },
                    { "name": "no_seed", "when": {} },
                    { "name": "bad_range", "when": { "y": { "min": 10, "max": 5 } }, "seed": "1" },
                    { "name": "bad_enum", "when": { "situation": "dancing" }, "seed": "1" },
                    { "name": "good", "when": { "inWorld": false, "biomes_typo": true }, "seed": "0" },
                    "not an object"
                  ]
                }
                """;
        SeedConfigJson.Result result = SeedConfigJson.parse(json, List.of());
        assertEquals(5, result.problems().size(), result.problems().toString());
        List<LocationRule> rules = result.permissions().rules();
        assertEquals(1, rules.size());
        assertEquals("good", rules.get(0).name());
        assertEquals("0", rules.get(0).seed().toString());
        assertEquals(1, result.warnings().size());
        assertTrue(result.warnings().get(0).contains("biomes_typo"));
        assertFalse(result.permissions().allows(rules.get(0), MusicCode.parse("MAS-AMB-0001")));
    }

    @Test
    void missingPiecesFallBackSafely() {
        SeedConfigJson.Result noTracks = SeedConfigJson.parse(
                "{ \"locations\": [ { \"name\": \"only\", \"when\": {}, \"seed\": \"10\" } ] }",
                TRACKS);
        assertEquals(TRACKS, noTracks.permissions().trackOrder());
        assertTrue(noTracks.problems().isEmpty());
        LocationRule only = noTracks.permissions().rules().get(0);
        assertTrue(noTracks.permissions().allows(only, MusicCode.parse("MAS-AMB-0001")));
        assertFalse(noTracks.permissions().allows(only, MusicCode.parse("MAS-CAV-0001")));

        SeedConfigJson.Result noLocations = SeedConfigJson.parse(
                "{ \"tracks\": [\"MAS-AMB-0001\"] }", TRACKS);
        assertEquals(1, noLocations.problems().size());
        assertTrue(noLocations.permissions().rules().isEmpty());
        assertTrue(noLocations.permissions().allows(LocationState.outOfWorld(false), null,
                MusicCode.parse("MAS-AMB-0001")));
    }

    @Test
    void unreadableDocumentsThrow() {
        assertThrows(IllegalArgumentException.class, () -> SeedConfigJson.parse("", TRACKS));
        assertThrows(IllegalArgumentException.class, () -> SeedConfigJson.parse("not json", TRACKS));
        assertThrows(IllegalArgumentException.class, () -> SeedConfigJson.parse("[]", TRACKS));
        assertThrows(IllegalArgumentException.class,
                () -> SeedConfigJson.parse("{ \"locations\": {} }", TRACKS));
        assertThrows(IllegalArgumentException.class,
                () -> SeedConfigJson.parse("{ \"tracks\": \"MAS-AMB-0001\", \"locations\": [] }", TRACKS));
    }

    @Test
    void serializerWritesOnlyConstraintsThatExist() {
        LocationWhen when = LocationWhen.builder()
                .inWorld(true)
                .y(IntRange.atMost(59))
                .light(IntRange.of(0))
                .dayTime(IntRange.between(13000, 23999))
                .biomes("minecraft:plains")
                .situations(MasSituation.COMBAT, MasSituation.MINING)
                .build();
        String text = SeedConfigJson.toJson(List.of("MAS-AMB-0001"),
                List.of(new LocationRule("cave", when, PlaySeed.parse("10"))));

        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        JsonObject entry = root.getAsJsonArray("locations").get(0).getAsJsonObject();
        assertEquals("cave", entry.get("name").getAsString());
        assertEquals("10", entry.get("seed").getAsString());
        JsonObject rendered = entry.getAsJsonObject("when");
        assertEquals(59, rendered.getAsJsonObject("y").get("max").getAsInt());
        assertFalse(rendered.getAsJsonObject("y").has("min"));
        assertEquals(0, rendered.get("light").getAsInt());
        assertEquals(13000, rendered.getAsJsonObject("dayTime").get("min").getAsInt());
        assertEquals(23999, rendered.getAsJsonObject("dayTime").get("max").getAsInt());
        assertEquals(2, rendered.getAsJsonArray("situation").size());
        assertFalse(rendered.has("night"));
        assertFalse(rendered.has("inWater"));
        assertFalse(rendered.has("screen"));
        assertEquals("minecraft:plains", rendered.getAsJsonArray("biomes").get(0).getAsString());

        assertTrue(SeedConfigJson.describe(LocationWhen.ANY).equals("{}"));
    }
}
