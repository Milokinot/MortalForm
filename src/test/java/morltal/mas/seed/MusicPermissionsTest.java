package morltal.mas.seed;

import morltal.mas.MasContext;
import morltal.mas.MasSituation;
import morltal.mas.MusicCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MusicPermissionsTest {

    private static final List<String> ORDER = List.of("MAS-AMB-0001", "MAS-AMB-0002");

    private static LocationRule rule(String name, LocationWhen when, String seed) {
        return new LocationRule(name, when, PlaySeed.parse(seed));
    }

    private static MasContext ctx(String biome, int y, int light, long dayTime,
                                  boolean raining, boolean thundering, MasSituation situation,
                                  boolean inWater) {
        return new MasContext(100L, dayTime, 1L, raining, thundering, biome, "minecraft:overworld",
                y, light, 0.0D, true, inWater, situation, 1f);
    }

    private static MasContext plains() {
        return ctx("minecraft:plains", 70, 15, 6000L, false, false, MasSituation.IDLE, false);
    }

    private static LocationState world(MasContext ctx) {
        return LocationState.inWorld(ctx, false, 100L);
    }

    private static String activeName(List<LocationRule> rules, LocationState state) {
        MusicPermissions permissions = new MusicPermissions(ORDER, rules);
        return permissions.active(state, null).map(LocationRule::name).orElse(null);
    }

    @Test
    void firstMatchingRuleWins() {
        MusicPermissions permissions = new MusicPermissions(ORDER, List.of(
                rule("first", LocationWhen.builder().inWorld(false).build(), "10"),
                rule("second", LocationWhen.ANY, "11")
        ));

        LocationRule first = permissions.active(LocationState.outOfWorld(false), null).orElseThrow();
        assertEquals("first", first.name());
        assertTrue(permissions.allows(first, MusicCode.parse("MAS-AMB-0001")));
        assertFalse(permissions.allows(first, MusicCode.parse("MAS-AMB-0002")));

        LocationRule second = permissions.active(world(plains()), null).orElseThrow();
        assertEquals("second", second.name());
        assertTrue(permissions.allows(second, MusicCode.parse("MAS-AMB-0001")));
        assertTrue(permissions.allows(second, MusicCode.parse("MAS-AMB-0002")));
    }

    @Test
    void bitOrderComesFromTheTrackListNotFromCodeOrder() {
        List<String> order = List.of("MAS-CAV-0001", "MAS-AMB-0001");
        MusicPermissions permissions = new MusicPermissions(order, List.of(
                rule("only_cave", LocationWhen.ANY, "10")));
        LocationRule onlyCave = permissions.rules().get(0);

        assertTrue(permissions.allows(onlyCave, MusicCode.parse("MAS-CAV-0001")));
        assertFalse(permissions.allows(onlyCave, MusicCode.parse("MAS-AMB-0001")));
    }

    @Test
    void unknownTracksAndMissingBitsAreAllowed() {
        MusicPermissions permissions = new MusicPermissions(List.of("MAS-AMB-0001"), List.of(
                rule("one", LocationWhen.ANY, "0"),
                rule("two", LocationWhen.ANY, "0")));
        LocationRule one = permissions.rules().get(0);
        LocationRule two = permissions.rules().get(1);

        assertFalse(permissions.allows(one, MusicCode.parse("MAS-AMB-0001")));
        assertTrue(permissions.allows(one, MusicCode.parse("MAS-AMB-0002")),
                "a code missing from the track list is not restricted");
        assertTrue(permissions.allows(two, MusicCode.parse("MAS-AMB-0002")));

        MusicPermissions twoBits = new MusicPermissions(ORDER, List.of(
                rule("short", LocationWhen.ANY, "0")));
        LocationRule shortSeed = twoBits.rules().get(0);
        assertFalse(twoBits.allows(shortSeed, MusicCode.parse("MAS-AMB-0001")));
        assertTrue(twoBits.allows(shortSeed, MusicCode.parse("MAS-AMB-0002")),
                "a bit past the end of the seed is allowed");
    }

    @Test
    void noMatchingRuleMeansNoRestriction() {
        MusicPermissions permissions = MusicPermissions.allowAll();
        assertTrue(permissions.active(LocationState.outOfWorld(false), null).isEmpty());
        assertTrue(permissions.allows(LocationState.outOfWorld(false), null,
                MusicCode.parse("MAS-AMB-0001")));
        assertTrue(permissions.allows(null, MusicCode.parse("MAS-AMB-0001")));

        MusicPermissions onlyMenu = new MusicPermissions(ORDER, List.of(
                rule("main_menu", LocationWhen.builder().inWorld(false).build(), "00")));
        assertTrue(onlyMenu.allows(world(plains()), null, MusicCode.parse("MAS-AMB-0001")));
        assertFalse(onlyMenu.allows(LocationState.outOfWorld(false), null,
                MusicCode.parse("MAS-AMB-0001")));
    }

    @Test
    void stockDefaultsListEveryLocationInOrderWithEverythingAllowed() {
        List<LocationRule> rules = LocationRule.defaults(2);
        assertEquals(List.of("main_menu", "game_start", "sleeping", "combat", "in_game_menu",
                        "mining", "cave", "storm", "rain", "underwater", "night", "day", "default"),
                rules.stream().map(LocationRule::name).toList());
        for (LocationRule rule : rules) {
            assertEquals("11", rule.seed().toString(), rule.name() + " must start unrestricted");
        }
        assertTrue(rules.get(rules.size() - 1).when().isUnconstrained());
    }

    @Test
    void stockDefaultsRouteEveryStateToItsLocation() {
        List<LocationRule> rules = LocationRule.defaults(1);

        assertEquals("main_menu", activeName(rules, LocationState.outOfWorld(true)));

        assertEquals("game_start", activeName(rules,
                LocationState.inWorld(plains(), false, 1L)));
        assertEquals("game_start", activeName(rules,
                LocationState.inWorld(plains(), false, LocationRule.GAME_START_TICKS)));
        assertEquals("day", activeName(rules,
                LocationState.inWorld(plains(), false, LocationRule.GAME_START_TICKS + 1L)));

        assertEquals("sleeping", activeName(rules, LocationState.inWorld(
                ctx("minecraft:plains", 70, 15, 14000L, true, true, MasSituation.SLEEPING, false),
                false, 5000L)));
        assertEquals("combat", activeName(rules, LocationState.inWorld(
                ctx("minecraft:plains", 70, 15, 6000L, false, false, MasSituation.COMBAT, false),
                true, 5000L)));
        assertEquals("in_game_menu", activeName(rules, LocationState.inWorld(
                plains(), true, 5000L)));
        assertEquals("mining", activeName(rules, LocationState.inWorld(
                ctx("minecraft:plains", 70, 15, 6000L, false, false, MasSituation.MINING, false),
                false, 5000L)));

        assertEquals("cave", activeName(rules, LocationState.inWorld(
                ctx("minecraft:plains", 59, 15, 14000L, true, true, MasSituation.IDLE, true),
                false, 5000L)));
        assertEquals("storm", activeName(rules, LocationState.inWorld(
                ctx("minecraft:plains", 60, 15, 6000L, true, true, MasSituation.IDLE, false),
                false, 5000L)));
        assertEquals("rain", activeName(rules, LocationState.inWorld(
                ctx("minecraft:plains", 60, 15, 6000L, true, false, MasSituation.IDLE, false),
                false, 5000L)));
        assertEquals("underwater", activeName(rules, LocationState.inWorld(
                ctx("minecraft:ocean", 70, 15, 6000L, false, false, MasSituation.IDLE, true),
                false, 5000L)));
        assertEquals("night", activeName(rules, LocationState.inWorld(
                ctx("minecraft:plains", 70, 15, 14000L, false, false, MasSituation.IDLE, false),
                false, 5000L)));
        assertEquals("day", activeName(rules, LocationState.inWorld(
                ctx("minecraft:plains", 70, 15, 6000L, false, false, MasSituation.IDLE, false),
                false, 5000L)));
    }
}
