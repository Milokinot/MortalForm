package morltal.mas;

/**
 * Everything MAS knows about one track.
 *
 * <p>Parsed from the JSON sidecar that sits next to the {@code .ogg}. Kept free of
 * Minecraft and JSON types so selection can be tested standalone.
 *
 * @param code         identity, never reused
 * @param title        display name
 * @param author       attribution, may be empty
 * @param lengthTicks  track duration in game ticks (20 per second)
 * @param loop         whether it restarts on natural end
 * @param fadeInTicks  fade-in duration
 * @param fadeOutTicks fade-out duration
 * @param volume       base volume, 0..1
 * @param priority     higher wins when several tracks are eligible
 * @param weight       preference among equal priority; higher is more likely to win
 * @param conditions   hard requirements; unsatisfied means disqualified
 * @param contentHash  hash of the audio file, to detect a swap behind an unchanged code
 */
public record TrackDescriptor(
        MusicCode code,
        String title,
        String author,
        int lengthTicks,
        boolean loop,
        int fadeInTicks,
        int fadeOutTicks,
        float volume,
        int priority,
        double weight,
        TrackConditions conditions,
        String contentHash
) {

    public TrackDescriptor {
        if (code == null) {
            throw new IllegalArgumentException("code is required");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title is required on " + code);
        }
        author = author == null ? "" : author;
        if (lengthTicks <= 0) {
            throw new IllegalArgumentException("lengthTicks must be positive on " + code + ", got " + lengthTicks);
        }
        if (fadeInTicks < 0) {
            throw new IllegalArgumentException("fadeInTicks cannot be negative on " + code);
        }
        if (fadeOutTicks < 0) {
            throw new IllegalArgumentException("fadeOutTicks cannot be negative on " + code);
        }
        if (volume < 0f || volume > 1f) {
            throw new IllegalArgumentException("volume out of range on " + code + ": " + volume);
        }
        if (weight < 0) {
            throw new IllegalArgumentException("weight cannot be negative on " + code);
        }
        conditions = conditions == null ? TrackConditions.ANY : conditions;
        contentHash = contentHash == null ? "" : contentHash;
    }

    /** Tick at which the fade-out starts, so the track is silent by its natural end. */
    public long fadeOutStartTick() {
        return Math.max(0L, (long) lengthTicks - fadeOutTicks);
    }
}
