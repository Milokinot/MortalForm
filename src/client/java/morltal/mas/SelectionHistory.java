package morltal.mas;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

/**
 * What has played recently, and when.
 *
 * <p>Two separate guards, both needed:
 * <ul>
 *   <li><b>Recent list</b> — the last {@code capacity} codes. A code in it is disqualified
 *       unless nothing else is eligible at all.</li>
 *   <li><b>Cooldown</b> — per-code wall-clock in ticks. Catches the case where the recent
 *       list has rolled over but a code still should not repeat this soon.</li>
 * </ul>
 */
public final class SelectionHistory {

    private final int capacity;
    private final Deque<MusicCode> recent = new ArrayDeque<>();
    private final Map<MusicCode, Long> lastPlayed = new HashMap<>();

    public SelectionHistory(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("History capacity must be at least 1, got " + capacity);
        }
        this.capacity = capacity;
    }

    public int capacity() {
        return capacity;
    }

    public boolean isRecent(MusicCode code) {
        return recent.contains(code);
    }

    public OptionalLong lastPlayed(MusicCode code) {
        Long tick = lastPlayed.get(code);
        return tick == null ? OptionalLong.empty() : OptionalLong.of(tick);
    }

    /**
     * True when {@code code} played within the cooldown window.
     *
     * <p>A tick that appears to run backwards (world change, clock reset) is treated as
     * not cooling down rather than as cooling down forever.
     */
    public boolean isCoolingDown(MusicCode code, long now, long cooldownTicks) {
        if (cooldownTicks <= 0) {
            return false;
        }
        Long last = lastPlayed.get(code);
        if (last == null) {
            return false;
        }
        long elapsed = now - last;
        return elapsed >= 0 && elapsed < cooldownTicks;
    }

    public void record(MusicCode code, long now) {
        recent.remove(code);
        recent.addLast(code);
        while (recent.size() > capacity) {
            recent.removeFirst();
        }
        lastPlayed.put(code, now);
    }

    public void clear() {
        recent.clear();
        lastPlayed.clear();
    }

    public int size() {
        return recent.size();
    }

    /** Oldest first, most recent last. */
    public List<MusicCode> recent() {
        return List.copyOf(recent);
    }
}
