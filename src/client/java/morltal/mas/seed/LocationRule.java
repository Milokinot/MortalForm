package morltal.mas.seed;

import morltal.mas.IntRange;
import morltal.mas.MasSituation;
import morltal.mas.Weather;

import java.util.List;

/**
 * One named location: when it applies, and which tracks its seed allows there.
 *
 * <p>The name only has to be unique enough to recognise in the log and the generated
 * guide; matching is done by {@link #when()}, never by the name.
 *
 * @param name label shown in the guide and logs
 * @param when condition that activates this location
 * @param seed one bit per track, in {@link MusicPermissions#trackOrder()} order
 */
public record LocationRule(String name, LocationWhen when, PlaySeed seed) {

    /** First 30 seconds after entering a world count as the game start. */
    public static final int GAME_START_TICKS = 20 * 30;

    public LocationRule {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("location name is required");
        }
        name = name.trim();
        when = when == null ? LocationWhen.ANY : when;
        if (seed == null) {
            throw new IllegalArgumentException("seed is required on location '" + name + "'");
        }
    }

    /**
     * The stock location list, checked top to bottom.
     *
     * <p>Every seed starts fully allowed, so an untouched config never mutes a track. The
     * rows exist so each place has its own bit string to edit; turning a bit into
     * {@code 0} is what forbids that track there.
     *
     * <p>Order is the meaning: game start and screens win over world conditions, depth and
     * weather win over time of day, and {@code day} / {@code default} catch whatever is
     * left. Edit or reorder rows in {@code mas-seeds.json}.
     */
    public static List<LocationRule> defaults(int bitCount) {
        PlaySeed allow = PlaySeed.allAllowed(bitCount);
        return List.of(
                new LocationRule("main_menu", LocationWhen.builder()
                        .inWorld(false)
                        .build(), allow),
                new LocationRule("game_start", LocationWhen.builder()
                        .inWorld(true)
                        .worldTicks(IntRange.atMost(GAME_START_TICKS))
                        .build(), allow),
                new LocationRule("sleeping", LocationWhen.builder()
                        .inWorld(true)
                        .situations(MasSituation.SLEEPING)
                        .build(), allow),
                new LocationRule("combat", LocationWhen.builder()
                        .inWorld(true)
                        .situations(MasSituation.COMBAT)
                        .build(), allow),
                new LocationRule("in_game_menu", LocationWhen.builder()
                        .inWorld(true)
                        .screen(true)
                        .build(), allow),
                new LocationRule("mining", LocationWhen.builder()
                        .inWorld(true)
                        .situations(MasSituation.MINING)
                        .build(), allow),
                new LocationRule("cave", LocationWhen.builder()
                        .inWorld(true)
                        .y(IntRange.atMost(59))
                        .build(), allow),
                new LocationRule("storm", LocationWhen.builder()
                        .inWorld(true)
                        .weather(Weather.THUNDER)
                        .build(), allow),
                new LocationRule("rain", LocationWhen.builder()
                        .inWorld(true)
                        .weather(Weather.RAIN)
                        .build(), allow),
                new LocationRule("underwater", LocationWhen.builder()
                        .inWorld(true)
                        .inWater(true)
                        .build(), allow),
                new LocationRule("night", LocationWhen.builder()
                        .inWorld(true)
                        .night(true)
                        .build(), allow),
                new LocationRule("day", LocationWhen.builder()
                        .inWorld(true)
                        .night(false)
                        .build(), allow),
                new LocationRule("default", LocationWhen.ANY, allow)
        );
    }
}
