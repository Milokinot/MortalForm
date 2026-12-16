package morltal.mas;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class TrackConditionsTest {

    private static MasContext context(long tick, boolean raining, boolean thundering, String biome,
                                      int y, int light, double speed, MasSituation situation) {
        return new MasContext(tick, 6000L, 3L, raining, thundering, biome, "minecraft:overworld",
                y, light, speed, true, false, situation, 1f);
    }

    private static MasContext plains() {
        return context(100L, false, false, "minecraft:plains", 70, 15, 0.0, MasSituation.IDLE);
    }

    @Test
    void anyMatchesEverythingAndSaysSo() {
        assertTrue(TrackConditions.ANY.matches(plains()));
        assertTrue(TrackConditions.any().isUnconstrained());
        assertTrue(new TrackConditions(null, null, null, null, null, null, null, null, null)
                .matches(plains()), "nulls normalize to no constraint");
    }

    @Test
    void dimensionIsAnAnyOfList() {
        TrackConditions conditions = new TrackConditions(
                List.of("minecraft:overworld", "minecraft:the_nether"),
                null, null, null, null, null, null, null, null);

        assertTrue(conditions.matches(plains()));
        assertFalse(conditions.matches(new MasContext(100L, 6000L, 3L, false, false,
                "minecraft:plains", "minecraft:the_end", 70, 15, 0.0, true, false, MasSituation.IDLE, 1f)));
    }

    @Test
    void biomeMatchesExactIds() {
        TrackConditions conditions = new TrackConditions(
                null, List.of("minecraft:dark_forest"), null, null, null, null, null, null, null);

        assertTrue(conditions.matches(context(1L, false, false, "minecraft:dark_forest", 70, 15, 0, MasSituation.IDLE)));
        assertFalse(conditions.matches(plains()));
    }

    @Test
    void biomeTagsNeedAResolverAndNeverMatchWithoutOne() {
        TrackConditions conditions = new TrackConditions(
                null, List.of("#minecraft:is_forest"), null, null, null, null, null, null, null);
        MasContext forest = context(1L, false, false, "minecraft:dark_forest", 70, 15, 0, MasSituation.IDLE);

        assertFalse(conditions.matches(forest), "a tag with no resolver cannot match");
        assertFalse(conditions.matches(forest, tag -> false));

        Predicate<String> resolver = tag -> tag.equals("minecraft:is_forest");
        assertTrue(conditions.matches(forest, resolver));
    }

    @Test
    void rangesAreInclusiveAndIndependent() {
        TrackConditions deep = new TrackConditions(null, null,
                IntRange.atMost(40), null, null, null, null, null, null);
        assertTrue(deep.matches(context(1L, false, false, "minecraft:plains", 40, 15, 0, MasSituation.IDLE)));
        assertFalse(deep.matches(context(1L, false, false, "minecraft:plains", 41, 15, 0, MasSituation.IDLE)));

        TrackConditions bright = new TrackConditions(null, null,
                null, IntRange.atLeast(8), null, null, null, null, null);
        assertTrue(bright.matches(context(1L, false, false, "minecraft:plains", 70, 8, 0, MasSituation.IDLE)));
        assertFalse(bright.matches(context(1L, false, false, "minecraft:plains", 70, 7, 0, MasSituation.IDLE)));

        TrackConditions night = new TrackConditions(null, null,
                null, null, IntRange.between(13000, 22999), null, null, null, null);
        assertFalse(night.matches(plains()), "tick 6000 is day");
    }

    @Test
    void weatherDerivesFromTheTwoFlags() {
        assertEquals(Weather.CLEAR, context(1L, false, false, "minecraft:plains", 70, 15, 0, MasSituation.IDLE).weather());
        assertEquals(Weather.RAIN, context(1L, true, false, "minecraft:plains", 70, 15, 0, MasSituation.IDLE).weather());
        assertEquals(Weather.THUNDER, context(1L, true, true, "minecraft:plains", 70, 15, 0, MasSituation.IDLE).weather());

        TrackConditions storm = new TrackConditions(null, null, null, null, null,
                List.of(Weather.THUNDER), null, null, null);
        assertTrue(storm.matches(context(1L, true, true, "minecraft:plains", 70, 15, 0, MasSituation.IDLE)));
        assertFalse(storm.matches(context(1L, true, false, "minecraft:plains", 70, 15, 0, MasSituation.IDLE)));
    }

    @Test
    void situationAndSpeedAndHealthAreAllHardFilters() {
        TrackConditions combat = new TrackConditions(null, null, null, null, null, null,
                List.of(MasSituation.COMBAT, MasSituation.BOSS), null, null);
        assertTrue(combat.matches(context(1L, false, false, "minecraft:plains", 70, 15, 0, MasSituation.COMBAT)));
        assertFalse(combat.matches(plains()));

        TrackConditions moving = new TrackConditions(null, null, null, null, null, null, null,
                DoubleRange.atLeast(0.15), null);
        assertTrue(moving.matches(context(1L, false, false, "minecraft:plains", 70, 15, 0.3, MasSituation.IDLE)));
        assertFalse(moving.matches(plains()));

        TrackConditions hurt = new TrackConditions(null, null, null, null, null, null, null, null,
                DoubleRange.atMost(0.3));
        assertFalse(hurt.matches(plains()));
        assertTrue(hurt.matches(new MasContext(1L, 6000L, 3L, false, false, "minecraft:plains",
                "minecraft:overworld", 70, 15, 0.0, true, false, MasSituation.COMBAT, 0.2f)));
    }

    @Test
    void isUnconstrainedDetectsTheTrivialCaseOnly() {
        assertFalse(new TrackConditions(null, null, IntRange.atMost(40), null, null,
                null, null, null, null).isUnconstrained());
        assertTrue(Set.of(TrackConditions.ANY).contains(TrackConditions.any()));
    }

    @Test
    void rangesRejectNonsense() {
        assertThrows(IllegalArgumentException.class, () -> IntRange.between(10, 5));
        assertThrows(IllegalArgumentException.class, () -> DoubleRange.between(1.0, 0.0));
    }
}
