package morltal.mas;

import java.util.Optional;

/**
 * The playback state machine: fade out, gap, fade in. No hard cuts.
 *
 * <p>Pure logic, no audio handle. {@link #volume(long)} is polled by the audio layer and
 * {@link #update(long)} is ticked once per game tick. Keeping the state machine separate
 * from the sound engine is what makes "no two tracks ever slam into each other" testable
 * instead of something you verify by ear.
 *
 * <pre>
 *   IDLE ──play──▶ FADING_IN ──▶ PLAYING ──▶ FADING_OUT ──▶ GAP ──▶ FADING_IN
 *                    ▲                          │            │
 *                    └──────────────────────────┴──▶ IDLE ◀──┘
 * </pre>
 */
public final class PlaybackController {

    public enum State {
        IDLE,
        FADING_IN,
        PLAYING,
        FADING_OUT,
        GAP
    }

    /** Default silence between tracks, in ticks. One second. */
    public static final int DEFAULT_GAP_TICKS = 20;

    private State state = State.IDLE;
    private TrackDescriptor current;
    private TrackDescriptor pending;
    private long stateStart;
    private long trackStart;
    private int gapTicks = DEFAULT_GAP_TICKS;

    public void setGapTicks(int gapTicks) {
        if (gapTicks < 0) {
            throw new IllegalArgumentException("gapTicks cannot be negative, got " + gapTicks);
        }
        this.gapTicks = gapTicks;
    }

    public int gapTicks() {
        return gapTicks;
    }

    /**
     * Ask for a track.
     *
     * <p>If nothing is playing it starts immediately. If something is, the request is
     * queued and the current track fades out first. Requesting again during a fade only
     * replaces the queued track — it does not restart the fade, which is what stops a
     * flapping context from producing a stutter.
     */
    public void play(long now, TrackDescriptor track) {
        if (track == null) {
            throw new IllegalArgumentException("track is required");
        }
        switch (state) {
            case IDLE -> startNow(now, track);
            case GAP -> pending = track;
            default -> {
                pending = track;
                if (state != State.FADING_OUT) {
                    state = State.FADING_OUT;
                    stateStart = now;
                }
            }
        }
    }

    private void startNow(long now, TrackDescriptor track) {
        current = track;
        pending = null;
        trackStart = now;
        stateStart = now;
        state = State.FADING_IN;
    }

    /** Fade out everything and go idle. */
    public void stop(long now) {
        if (state == State.IDLE) {
            return;
        }
        pending = null;
        if (current == null || state == State.GAP) {
            current = null;
            state = State.IDLE;
            return;
        }
        if (state != State.FADING_OUT) {
            state = State.FADING_OUT;
            stateStart = now;
        }
    }

    /** Hard reset, no fade. For world unload and config reload. */
    public void reset() {
        state = State.IDLE;
        current = null;
        pending = null;
        stateStart = 0L;
        trackStart = 0L;
    }

    /** Advance the machine. Call once per game tick. */
    public void update(long now) {
        long elapsed = now - stateStart;
        switch (state) {
            case IDLE -> {
                // nothing to do
            }
            case FADING_IN -> {
                if (current != null && elapsed >= current.fadeInTicks()) {
                    state = State.PLAYING;
                }
            }
            case PLAYING -> {
                if (current == null) {
                    state = State.IDLE;
                    break;
                }
                if (current.loop()) {
                    if (now - trackStart >= current.lengthTicks()) {
                        trackStart = now;
                    }
                } else if (pending == null && now - trackStart >= current.fadeOutStartTick()) {
                    state = State.FADING_OUT;
                    stateStart = now;
                }
            }
            case FADING_OUT -> {
                long fade = current == null ? 0L : current.fadeOutTicks();
                if (elapsed >= fade) {
                    current = null;
                    if (pending != null) {
                        state = State.GAP;
                        stateStart = now;
                    } else {
                        state = State.IDLE;
                    }
                }
            }
            case GAP -> {
                if (elapsed >= gapTicks) {
                    if (pending == null) {
                        state = State.IDLE;
                    } else {
                        current = pending;
                        pending = null;
                        trackStart = now;
                        stateStart = now;
                        state = State.FADING_IN;
                    }
                }
            }
        }
    }

    /** Current output volume, 0..1, after fades. */
    public float volume(long now) {
        long elapsed = now - stateStart;
        return switch (state) {
            case IDLE, GAP -> 0f;
            case FADING_IN -> {
                if (current == null) {
                    yield 0f;
                }
                int fade = current.fadeInTicks();
                yield fade <= 0 ? current.volume() : current.volume() * fraction(elapsed, fade);
            }
            case PLAYING -> current == null ? 0f : current.volume();
            case FADING_OUT -> {
                if (current == null) {
                    yield 0f;
                }
                int fade = current.fadeOutTicks();
                yield fade <= 0 ? 0f : current.volume() * (1f - fraction(elapsed, fade));
            }
        };
    }

    private static float fraction(long elapsed, int span) {
        if (span <= 0) {
            return 1f;
        }
        float f = (float) elapsed / (float) span;
        if (f < 0f) {
            return 0f;
        }
        return Math.min(f, 1f);
    }

    public boolean isAudible(long now) {
        return volume(now) > 0.0001f;
    }

    public State state() {
        return state;
    }

    public Optional<TrackDescriptor> current() {
        return Optional.ofNullable(current);
    }

    public Optional<TrackDescriptor> pending() {
        return Optional.ofNullable(pending);
    }

    /** True while a track owns the output, including its fade-in. */
    public boolean isActive() {
        return state == State.FADING_IN || state == State.PLAYING || state == State.FADING_OUT;
    }

    /** Ticks since the current track actually started, or 0 when idle. */
    public long elapsedTicks(long now) {
        return current == null || state == State.IDLE ? 0L : now - trackStart;
    }
}
