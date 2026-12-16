package morltal.mas;

import java.util.List;
import java.util.function.Predicate;

/**
 * Hard requirements for a track.
 *
 * <p>An absent field is no constraint. A present field that is unsatisfied disqualifies
 * the track outright — this is a filter, not a score. Scoring happens in
 * {@link Selector}.
 *
 * <p>An empty list is the same as an absent field: no constraint. Lists are "any of".
 */
public record TrackConditions(
        List<String> dimensions,
        List<String> biomes,
        IntRange y,
        IntRange light,
        IntRange dayTime,
        List<Weather> weather,
        List<MasSituation> situations,
        DoubleRange speed,
        DoubleRange health
) {

    public static final TrackConditions ANY =
            new TrackConditions(List.of(), List.of(), null, null, null,
                    List.of(), List.of(), null, null);

    public TrackConditions {
        dimensions = dimensions == null ? List.of() : List.copyOf(dimensions);
        biomes = biomes == null ? List.of() : List.copyOf(biomes);
        weather = weather == null ? List.of() : List.copyOf(weather);
        situations = situations == null ? List.of() : List.copyOf(situations);
    }

    public static TrackConditions any() {
        return ANY;
    }

    /**
     * Does {@code ctx} satisfy every constraint?
     *
     * <p>Convenience overload for contexts with no biome tags to resolve.
     */
    public boolean matches(MasContext ctx) {
        return matches(ctx, null);
    }

    /**
     * @param ctx          the context to test
     * @param biomeTagTest resolves a biome tag id (the part after {@code '#'}) to whether the
     *                     current biome carries it. May be {@code null}; tag entries then
     *                     never match. Exact biome ids work without it.
     */
    public boolean matches(MasContext ctx, Predicate<String> biomeTagTest) {
        if (!dimensions.isEmpty() && !dimensions.contains(ctx.dimension())) {
            return false;
        }
        if (!biomes.isEmpty() && !matchesBiome(ctx.biome(), biomeTagTest)) {
            return false;
        }
        if (y != null && !y.contains(ctx.y())) {
            return false;
        }
        if (light != null && !light.contains(ctx.lightLevel())) {
            return false;
        }
        if (dayTime != null && !dayTime.contains(ctx.dayTime())) {
            return false;
        }
        if (!weather.isEmpty() && !weather.contains(ctx.weather())) {
            return false;
        }
        if (!situations.isEmpty() && !situations.contains(ctx.situation())) {
            return false;
        }
        if (speed != null && !speed.contains(ctx.horizontalSpeed())) {
            return false;
        }
        if (health != null && !health.contains(ctx.healthFraction())) {
            return false;
        }
        return true;
    }

    private boolean matchesBiome(String biome, Predicate<String> biomeTagTest) {
        for (String entry : biomes) {
            if (entry.startsWith("#")) {
                if (biomeTagTest != null && biomeTagTest.test(entry.substring(1))) {
                    return true;
                }
            } else if (entry.equals(biome)) {
                return true;
            }
        }
        return false;
    }

    /** True when this condition set places no constraint at all. */
    public boolean isUnconstrained() {
        return dimensions.isEmpty() && biomes.isEmpty() && y == null && light == null
                && dayTime == null && weather.isEmpty() && situations.isEmpty()
                && speed == null && health == null;
    }
}
