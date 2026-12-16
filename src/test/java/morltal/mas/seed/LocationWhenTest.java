package morltal.mas.seed;

import morltal.mas.IntRange;
import morltal.mas.MasContext;
import morltal.mas.MasSituation;
import morltal.mas.Weather;
import org.junit.jupiter.api.Test;

import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class LocationWhenTest {

    private static MasContext ctx(String biome, String dimension, int y, int light, long dayTime,
                                  boolean raining, boolean thundering, MasSituation situation,
                                  boolean inWater) {
        return new MasContext(100L, dayTime, 1L, raining, thundering, biome, dimension,
                y, light, 0.0D, true, inWater, situation, 1f);
    }

    private static MasContext plains() {
        return ctx("minecraft:plains", "minecraft:overworld", 70, 15, 6000L,
                false, false, MasSituation.IDLE, false);
    }

    private static LocationState world(MasContext ctx) {
        return LocationState.inWorld(ctx, false, 100L);
    }

    @Test
    void stateNeedsAContextExactlyWhenInWorld() {
        assertThrows(IllegalArgumentException.class,
                () -> new LocationState(true, false, 0L, null));
        assertThrows(IllegalArgumentException.class,
                () -> new LocationState(false, false, 0L, plains()));
        assertThrows(IllegalArgumentException.class,
                () -> LocationState.inWorld(plains(), false, -1L));
        assertThrows(IllegalArgumentException.class,
                () -> LocationState.inWorld(null, false, 0L));

        LocationState outside = LocationState.outOfWorld(true);
        assertFalse(outside.inWorld());
        assertTrue(outside.screenOpen());
        assertEquals(0L, outside.worldTicks());
        assertNull(outside.ctx());
    }

    @Test
    void anyMatchesOutOfWorldAndInWorldStates() {
        assertTrue(LocationWhen.ANY.isUnconstrained());
        assertTrue(LocationWhen.ANY.matches(LocationState.outOfWorld(false)));
        assertTrue(LocationWhen.ANY.matches(world(plains())));
        assertTrue(LocationWhen.ANY.matches(world(plains()), tag -> false));
    }

    @Test
    void worldAndScreenAndWorldTicksAreTestedOutsideTheContext() {
        LocationWhen outside = LocationWhen.builder().inWorld(false).build();
        assertTrue(outside.matches(LocationState.outOfWorld(false)));
        assertFalse(outside.matches(world(plains())));
        assertFalse(outside.isUnconstrained());

        LocationWhen menu = LocationWhen.builder().inWorld(true).screen(true).build();
        assertTrue(menu.matches(LocationState.inWorld(plains(), true, 5L)));
        assertFalse(menu.matches(LocationState.inWorld(plains(), false, 5L)));
        assertFalse(menu.matches(LocationState.outOfWorld(true)));

        LocationWhen early = LocationWhen.builder().inWorld(true)
                .worldTicks(IntRange.atMost(600)).build();
        assertTrue(early.matches(LocationState.inWorld(plains(), false, 600L)));
        assertFalse(early.matches(LocationState.inWorld(plains(), false, 601L)));
        assertFalse(early.matches(LocationState.outOfWorld(false)),
                "a world clock cannot run outside a world");
    }

    @Test
    void contextConditionsMatchTheirFields() {
        assertTrue(LocationWhen.builder().situations(MasSituation.COMBAT).build()
                .matches(world(ctx("minecraft:plains", "minecraft:overworld", 70, 15, 6000L,
                        false, false, MasSituation.COMBAT, false))));
        assertFalse(LocationWhen.builder().situations(MasSituation.COMBAT).build()
                .matches(world(plains())));

        assertTrue(LocationWhen.builder().weather(Weather.RAIN).build()
                .matches(world(ctx("minecraft:plains", "minecraft:overworld", 70, 15, 6000L,
                        true, false, MasSituation.IDLE, false))));
        assertFalse(LocationWhen.builder().weather(Weather.RAIN).build()
                .matches(world(ctx("minecraft:plains", "minecraft:overworld", 70, 15, 6000L,
                        true, true, MasSituation.IDLE, false))),
                "a thunderstorm reports THUNDER, not RAIN");

        assertTrue(LocationWhen.builder().dimensions("minecraft:the_nether").build()
                .matches(world(ctx("minecraft:nether_wastes", "minecraft:the_nether", 70, 15, 6000L,
                        false, false, MasSituation.IDLE, false))));
        assertFalse(LocationWhen.builder().dimensions("minecraft:the_nether").build()
                .matches(world(plains())));

        LocationWhen numbers = LocationWhen.builder()
                .y(IntRange.between(10, 80))
                .light(IntRange.atMost(4))
                .dayTime(IntRange.atLeast(13000))
                .build();
        assertTrue(numbers.matches(world(ctx("minecraft:plains", "minecraft:overworld", 40, 2, 14000L,
                false, false, MasSituation.IDLE, false))));
        assertFalse(numbers.matches(world(plains())));
        assertFalse(LocationWhen.builder().y(IntRange.atMost(59)).build().matches(world(plains())));
        assertFalse(LocationWhen.builder().light(IntRange.atMost(4)).build().matches(world(plains())));
        assertFalse(LocationWhen.builder().dayTime(IntRange.atLeast(13000)).build()
                .matches(world(plains())));

        assertTrue(LocationWhen.builder().night(true).build()
                .matches(world(ctx("minecraft:plains", "minecraft:overworld", 70, 15, 14000L,
                        false, false, MasSituation.IDLE, false))));
        assertFalse(LocationWhen.builder().night(true).build().matches(world(plains())));
        assertTrue(LocationWhen.builder().night(false).build().matches(world(plains())));

        assertTrue(LocationWhen.builder().inWater(true).build()
                .matches(world(ctx("minecraft:ocean", "minecraft:overworld", 40, 15, 6000L,
                        false, false, MasSituation.IDLE, true))));
        assertFalse(LocationWhen.builder().inWater(true).build().matches(world(plains())));
    }

    @Test
    void biomeEntriesMatchExactIdsAndTags() {
        MasContext forest = ctx("minecraft:dark_forest", "minecraft:overworld", 70, 15, 6000L,
                false, false, MasSituation.IDLE, false);
        LocationWhen exact = LocationWhen.builder().biomes("minecraft:plains", "minecraft:desert").build();
        assertTrue(exact.matches(world(plains())));
        assertFalse(exact.matches(world(forest)));

        LocationWhen tag = LocationWhen.builder().biomes("#minecraft:is_forest").build();
        assertFalse(tag.matches(world(forest)), "a tag with no resolver cannot match");
        assertFalse(tag.matches(world(forest), id -> false));
        // The resolver is built for the current biome (see ContextSampler): it receives the
        // tag id only. The forest resolver knows is_forest; the plains one returns false.
        Predicate<String> forestResolver = id -> id.equals("minecraft:is_forest");
        assertTrue(tag.matches(world(forest), forestResolver));
        assertFalse(tag.matches(world(plains()), id -> false));
    }

    @Test
    void worldConditionsNeverMatchAnOutOfWorldState() {
        LocationState outside = LocationState.outOfWorld(false);
        assertFalse(LocationWhen.builder().situations(MasSituation.IDLE).build().matches(outside));
        assertFalse(LocationWhen.builder().y(IntRange.atMost(59)).build().matches(outside));
        assertFalse(LocationWhen.builder().weather(Weather.CLEAR).build().matches(outside));
        assertFalse(LocationWhen.builder().biomes("minecraft:plains").build().matches(outside));
        assertFalse(LocationWhen.builder().dimensions("minecraft:overworld").build().matches(outside));
        assertFalse(LocationWhen.builder().night(false).build().matches(outside));
        assertFalse(LocationWhen.builder().inWater(false).build().matches(outside));

        // ...but a clause that only talks about the outside still matches it.
        assertTrue(LocationWhen.builder().inWorld(false).build().matches(outside));
    }
}
