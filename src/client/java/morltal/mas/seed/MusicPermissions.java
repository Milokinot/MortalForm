package morltal.mas.seed;

import morltal.mas.MusicCode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The loaded permission table: which track code sits at which bit position, and the
 * ordered location rules that decide which seed applies right now.
 *
 * <p>Pure data and pure functions — no files, no Minecraft types — so every rule of the
 * seed system is unit-testable without a running client.
 */
public final class MusicPermissions {

    private static final MusicPermissions ALLOW_ALL = new MusicPermissions(List.of(), List.of());

    private final List<String> trackOrder;
    private final Map<String, Integer> bitByCode;
    private final List<LocationRule> rules;

    public MusicPermissions(List<String> trackOrder, List<LocationRule> rules) {
        this.trackOrder = trackOrder == null ? List.of() : List.copyOf(trackOrder);
        this.rules = rules == null ? List.of() : List.copyOf(rules);
        Map<String, Integer> bits = new HashMap<>();
        for (int i = 0; i < this.trackOrder.size(); i++) {
            bits.putIfAbsent(this.trackOrder.get(i), i);
        }
        this.bitByCode = Map.copyOf(bits);
    }

    /** Nothing restricted: every track is allowed in every location. */
    public static MusicPermissions allowAll() {
        return ALLOW_ALL;
    }

    /** Track codes in bit order: index 0 is the leftmost character of every seed. */
    public List<String> trackOrder() {
        return trackOrder;
    }

    public List<LocationRule> rules() {
        return rules;
    }

    /**
     * The first rule whose condition matches, or empty when none does.
     *
     * <p>First match wins: the matched row's seed is the whole answer for that moment, so
     * reordering rows changes which location governs an overlap.
     */
    public Optional<LocationRule> active(LocationState state, Predicate<String> biomeTagTest) {
        for (LocationRule rule : rules) {
            if (rule.when().matches(state, biomeTagTest)) {
                return Optional.of(rule);
            }
        }
        return Optional.empty();
    }

    /**
     * Is {@code code} allowed by {@code rule}?
     *
     * <p>A code that is not in the track order, or whose bit lies past the end of the seed,
     * is allowed. New tracks must not be silenced by a config written before they existed;
     * the guide lists those codes so the omission is visible.
     */
    public boolean allows(LocationRule rule, MusicCode code) {
        if (rule == null || code == null) {
            return true;
        }
        Integer bit = bitByCode.get(code.format());
        if (bit == null) {
            return true;
        }
        PlaySeed seed = rule.seed();
        return bit >= seed.length() || seed.allowed(bit);
    }

    /**
     * Convenience: resolve the active rule and test the track against it. No matching rule
     * means no restriction.
     */
    public boolean allows(LocationState state, Predicate<String> biomeTagTest, MusicCode code) {
        return active(state, biomeTagTest).map(rule -> allows(rule, code)).orElse(true);
    }
}
