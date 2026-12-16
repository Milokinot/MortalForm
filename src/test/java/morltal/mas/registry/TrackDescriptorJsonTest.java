package morltal.mas.registry;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import morltal.mas.MasSituation;
import morltal.mas.TrackDescriptor;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrackDescriptorJsonTest {

    private static JsonObject resource(String path) {
        try (InputStream in = TrackDescriptorJsonTest.class.getResourceAsStream(path)) {
            assertNotNull(in, "missing shipped descriptor: " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("could not read " + path, e);
        }
    }

    private static JsonObject inline(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    @Test
    void parsesTheShippedCaveDescriptor() {
        TrackDescriptor track = TrackDescriptorJson.parse(
                resource("/assets/mortal-form/mas/tracks/mas-cav-0001.json"));

        assertEquals("MAS-CAV-0001", track.code().format());
        assertEquals("Deep Stone", track.title());
        assertEquals(3680, track.lengthTicks());
        assertFalse(track.loop());
        assertEquals(40, track.fadeInTicks());
        assertEquals(80, track.fadeOutTicks());
        assertEquals(0.7f, track.volume(), 0.0001f);
        assertEquals(10, track.priority());
        assertEquals(1.0, track.weight(), 0.0001);
    }

    @Test
    void parsesConditionsIncludingRangesAndEnumLists() {
        TrackDescriptor track = TrackDescriptorJson.parse(
                resource("/assets/mortal-form/mas/tracks/mas-cav-0001.json"));

        var conditions = track.conditions();
        assertEquals(List.of("minecraft:overworld"), conditions.dimensions());
        assertEquals(40, conditions.y().max());
        assertEquals(4, conditions.light().max());
        assertEquals(List.of(MasSituation.MINING, MasSituation.IDLE), conditions.situations());
        assertTrue(conditions.biomes().isEmpty());
        assertNull(conditions.speed());
    }

    @Test
    void rangesAcceptMinMaxFromToAndBareValues() {
        TrackDescriptor a = TrackDescriptorJson.parse(inline("""
                {"code":"MAS-AMB-0001","lengthTicks":100,"conditions":{"y":{"min":10,"max":20}}}
                """));
        assertEquals(10, a.conditions().y().min());
        assertEquals(20, a.conditions().y().max());

        TrackDescriptor b = TrackDescriptorJson.parse(inline("""
                {"code":"MAS-AMB-0002","lengthTicks":100,"conditions":{"dayTime":{"from":13000,"to":23000}}}
                """));
        assertEquals(13000, b.conditions().dayTime().min());
        assertEquals(23000, b.conditions().dayTime().max());

        TrackDescriptor c = TrackDescriptorJson.parse(inline("""
                {"code":"MAS-AMB-0003","lengthTicks":100,"conditions":{"light":7}}
                """));
        assertEquals(7, c.conditions().light().min());
        assertEquals(7, c.conditions().light().max());

        TrackDescriptor d = TrackDescriptorJson.parse(inline("""
                {"code":"MAS-AMB-0004","lengthTicks":100,"conditions":{"speed":{"min":0.15},"health":{"max":0.3}}}
                """));
        assertEquals(0.15, d.conditions().speed().min(), 0.0001);
        assertEquals(0.3, d.conditions().health().max(), 0.0001);
        assertEquals(Double.POSITIVE_INFINITY, d.conditions().speed().max());
        assertEquals(Double.NEGATIVE_INFINITY, d.conditions().health().min());
    }

    @Test
    void aDescriptorWithoutConditionsIsUnconstrained() {
        TrackDescriptor track = TrackDescriptorJson.parse(inline("""
                {"code":"MAS-MEN-0001","title":"Menu","lengthTicks":600}
                """));

        assertTrue(track.conditions().isUnconstrained());
        assertEquals("", track.author());
        assertEquals(0, track.priority());
        assertEquals(1.0, track.weight(), 0.0001);
    }

    @Test
    void enumValuesAreCaseInsensitive() {
        TrackDescriptor track = TrackDescriptorJson.parse(inline("""
                {"code":"MAS-STO-0001","lengthTicks":100,
                 "conditions":{"weather":["rain","Thunder"],"situation":["combat"]}}
                """));

        assertEquals(2, track.conditions().weather().size());
        assertEquals(List.of(morltal.mas.MasSituation.COMBAT), track.conditions().situations());
    }

    @Test
    void errorsNameTheTrackTheyCameFrom() {
        IllegalArgumentException badCode = assertThrows(IllegalArgumentException.class,
                () -> TrackDescriptorJson.parse(inline("{\"code\":\"MAS-CA-12\",\"lengthTicks\":100}")));
        assertTrue(badCode.getMessage().contains("MAS-CA-12"), badCode.getMessage());

        IllegalArgumentException badWeather = assertThrows(IllegalArgumentException.class,
                () -> TrackDescriptorJson.parse(inline("""
                        {"code":"MAS-RAI-0001","lengthTicks":100,"conditions":{"weather":["hail"]}}
                        """)));
        assertTrue(badWeather.getMessage().contains("MAS-RAI-0001"), badWeather.getMessage());

        assertThrows(IllegalArgumentException.class,
                () -> TrackDescriptorJson.parse(inline("{\"lengthTicks\":100}")),
                "code is required");
        assertThrows(IllegalArgumentException.class, () -> TrackDescriptorJson.parse(null));
    }
}
