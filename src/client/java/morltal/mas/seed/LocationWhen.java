package morltal.mas.seed;

import morltal.mas.IntRange;
import morltal.mas.MasContext;
import morltal.mas.MasSituation;
import morltal.mas.Weather;

import java.util.List;
import java.util.function.Predicate;

/**
 * The condition clause of a {@link LocationRule}: when does this location apply?
 *
 * <p>Same rule as {@link morltal.mas.TrackConditions}: an absent field is no constraint, a
 * present field that is unsatisfied rejects the location, and lists are "any of". A
 * constraint that needs a world (biome, y, weather, situation, ...) never matches an
 * out-of-world state.
 */
public record LocationWhen(
        Boolean inWorld,
        Boolean screen,
        IntRange worldTicks,
        List<MasSituation> situations,
        List<Weather> weather,
        List<String> biomes,
        List<String> dimensions,
        IntRange y,
        IntRange light,
        IntRange dayTime,
        Boolean night,
        Boolean inWater
) {

    public static final LocationWhen ANY = new LocationWhen(null, null, null,
            List.of(), List.of(), List.of(), List.of(), null, null, null, null, null);

    public LocationWhen {
        situations = situations == null ? List.of() : List.copyOf(situations);
        weather = weather == null ? List.of() : List.copyOf(weather);
        biomes = biomes == null ? List.of() : List.copyOf(biomes);
        dimensions = dimensions == null ? List.of() : List.copyOf(dimensions);
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean matches(LocationState state) {
        return matches(state, null);
    }

    /**
     * @param state        where the player is right now
     * @param biomeTagTest resolves a biome tag id (without the leading {@code '#'}) to
     *                     whether the current biome carries it; may be {@code null}
     */
    public boolean matches(LocationState state, Predicate<String> biomeTagTest) {
        if (state == null) {
            throw new IllegalArgumentException("state is required");
        }
        if (inWorld != null && state.inWorld() != inWorld) {
            return false;
        }
        if (screen != null && state.screenOpen() != screen) {
            return false;
        }
        if (worldTicks != null && !worldTicks.contains(state.worldTicks())) {
            return false;
        }

        MasContext ctx = state.ctx();
        if (ctx == null) {
            return situations.isEmpty() && weather.isEmpty() && biomes.isEmpty()
                    && dimensions.isEmpty() && y == null && light == null
                    && dayTime == null && night == null && inWater == null;
        }

        if (!situations.isEmpty() && !situations.contains(ctx.situation())) {
            return false;
        }
        if (!weather.isEmpty() && !weather.contains(ctx.weather())) {
            return false;
        }
        if (!biomes.isEmpty() && !matchesBiome(ctx.biome(), biomeTagTest)) {
            return false;
        }
        if (!dimensions.isEmpty() && !dimensions.contains(ctx.dimension())) {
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
        if (night != null && ctx.isNight() != night) {
            return false;
        }
        if (inWater != null && ctx.inWater() != inWater) {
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

    /** True when this clause places no constraint and matches every state. */
    public boolean isUnconstrained() {
        return inWorld == null && screen == null && worldTicks == null
                && situations.isEmpty() && weather.isEmpty() && biomes.isEmpty()
                && dimensions.isEmpty() && y == null && light == null
                && dayTime == null && night == null && inWater == null;
    }

    /** Small fluent builder so rules read as clauses instead of twelve positional arguments. */
    public static final class Builder {
        private Boolean inWorld;
        private Boolean screen;
        private IntRange worldTicks;
        private List<MasSituation> situations = List.of();
        private List<Weather> weather = List.of();
        private List<String> biomes = List.of();
        private List<String> dimensions = List.of();
        private IntRange y;
        private IntRange light;
        private IntRange dayTime;
        private Boolean night;
        private Boolean inWater;

        private Builder() {
        }

        public Builder inWorld(Boolean value) {
            this.inWorld = value;
            return this;
        }

        public Builder screen(Boolean value) {
            this.screen = value;
            return this;
        }

        public Builder worldTicks(IntRange value) {
            this.worldTicks = value;
            return this;
        }

        public Builder situations(MasSituation... values) {
            this.situations = values == null ? List.of() : List.of(values);
            return this;
        }

        public Builder weather(Weather... values) {
            this.weather = values == null ? List.of() : List.of(values);
            return this;
        }

        public Builder biomes(String... values) {
            this.biomes = values == null ? List.of() : List.of(values);
            return this;
        }

        public Builder dimensions(String... values) {
            this.dimensions = values == null ? List.of() : List.of(values);
            return this;
        }

        public Builder y(IntRange value) {
            this.y = value;
            return this;
        }

        public Builder light(IntRange value) {
            this.light = value;
            return this;
        }

        public Builder dayTime(IntRange value) {
            this.dayTime = value;
            return this;
        }

        public Builder night(Boolean value) {
            this.night = value;
            return this;
        }

        public Builder inWater(Boolean value) {
            this.inWater = value;
            return this;
        }

        public LocationWhen build() {
            return new LocationWhen(inWorld, screen, worldTicks, situations, weather, biomes,
                    dimensions, y, light, dayTime, night, inWater);
        }
    }
}
