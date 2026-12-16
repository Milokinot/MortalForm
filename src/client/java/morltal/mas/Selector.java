package morltal.mas;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Context snapshot in, one track out.
 *
 * <p>Four stages, in order: hard filter (track conditions and the location's permission
 * seed) → anti-repeat → rank → pick. Ties break on code ascending, so selection is a pure
 * function of the candidate set, the context and the history — reproducible when
 * debugging, which matters more than it sounds.
 */
public final class Selector {

    /** Default number of recent codes kept out of rotation. */
    public static final int DEFAULT_HISTORY = 8;
    /** Default cooldown per code: 5 minutes of game time. */
    public static final long DEFAULT_COOLDOWN_TICKS = 20L * 60L * 5L;
    /** Priority lead that lets a track cut in front of whatever is playing. */
    public static final int PREEMPT_PRIORITY_JUMP = 20;

    private final SelectionHistory history;
    private final long cooldownTicks;

    public Selector() {
        this(DEFAULT_HISTORY, DEFAULT_COOLDOWN_TICKS);
    }

    public Selector(int historyCapacity, long cooldownTicks) {
        if (cooldownTicks < 0) {
            throw new IllegalArgumentException("cooldownTicks cannot be negative, got " + cooldownTicks);
        }
        this.history = new SelectionHistory(historyCapacity);
        this.cooldownTicks = cooldownTicks;
    }

    public SelectionHistory history() {
        return history;
    }

    public long cooldownTicks() {
        return cooldownTicks;
    }

    public Optional<TrackDescriptor> select(List<TrackDescriptor> candidates, MasContext ctx) {
        return select(candidates, ctx, null);
    }

    /**
     * @param candidates   every registered track; order does not matter
     * @param ctx          current context snapshot
     * @param biomeTagTest resolves biome tags; may be {@code null}
     * @return the chosen track, or empty when nothing is eligible
     */
    public Optional<TrackDescriptor> select(List<TrackDescriptor> candidates, MasContext ctx,
                                            Predicate<String> biomeTagTest) {
        return select(candidates, ctx, biomeTagTest, null);
    }

    /**
     * @param allowed permission gate from the active location's seed; {@code null} means
     *                no gate. A track it rejects is disqualified before ranking, exactly
     *                like an unsatisfied condition — priority cannot override it.
     */
    public Optional<TrackDescriptor> select(List<TrackDescriptor> candidates, MasContext ctx,
                                            Predicate<String> biomeTagTest,
                                            Predicate<MusicCode> allowed) {
        if (candidates == null || candidates.isEmpty()) {
            return Optional.empty();
        }

        List<TrackDescriptor> eligible = new ArrayList<>();
        for (TrackDescriptor track : candidates) {
            if (allowed != null && !allowed.test(track.code())) {
                continue;
            }
            if (track.conditions().matches(ctx, biomeTagTest)) {
                eligible.add(track);
            }
        }
        if (eligible.isEmpty()) {
            return Optional.empty();
        }

        List<TrackDescriptor> fresh = new ArrayList<>(eligible.size());
        for (TrackDescriptor track : eligible) {
            MusicCode code = track.code();
            if (!history.isRecent(code) && !history.isCoolingDown(code, ctx.tick(), cooldownTicks)) {
                fresh.add(track);
            }
        }

        // If everything is on cooldown, replaying something beats silence.
        List<TrackDescriptor> pool = fresh.isEmpty() ? eligible : fresh;
        pool.sort(ranking());
        return Optional.of(pool.get(0));
    }

    /**
     * Ranking used inside the eligible pool.
     *
     * <ol>
     *   <li>{@code priority} descending — decides who wins</li>
     *   <li>{@code weight} descending — preference among equals</li>
     *   <li>least recently played first; never played beats everything</li>
     *   <li>code ascending — total order, so no tie is left to chance</li>
     * </ol>
     */
    private Comparator<TrackDescriptor> ranking() {
        return Comparator.comparingInt(TrackDescriptor::priority).reversed()
                .thenComparing(Comparator.comparingDouble(TrackDescriptor::weight).reversed())
                .thenComparingLong(track -> history.lastPlayed(track.code()).orElse(Long.MIN_VALUE))
                .thenComparing(TrackDescriptor::code);
    }

    /** Record that a track actually started playing. */
    public void onPlayed(MusicCode code, long now) {
        history.record(code, now);
    }

    /**
     * Should {@code candidate} interrupt {@code playing}?
     *
     * <p>Only a clear priority jump does it. Equal-priority tracks wait their turn through
     * the normal transition, so ambient music never fights with ambient music.
     */
    public static boolean shouldPreempt(TrackDescriptor playing, TrackDescriptor candidate) {
        if (playing == null || candidate == null) {
            return candidate != null;
        }
        return (long) candidate.priority() - (long) playing.priority() >= PREEMPT_PRIORITY_JUMP;
    }
}
