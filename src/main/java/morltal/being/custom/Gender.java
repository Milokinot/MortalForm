package morltal.being.custom;

import java.util.Locale;

/**
 * The two body shapes MF supports.
 *
 * <p>Arm width is not cosmetic trivia: it is the actual geometry difference between the
 * vanilla player models. {@link #MALE} uses the wide model (4-pixel arms), {@link #FEMALE}
 * the slim model (3-pixel arms). Everything else — clipping, arm boxes, sleeve UVs — follows
 * from that, so it has to be one value, not a setting per body part.
 *
 * <p>{@link #layerTag} is the first path segment that marks a clothes layer as belonging to
 * one gender: {@code clothes/male/shirt}, {@code clothes/female/dress}. Anything else is
 * unisex.
 */
public enum Gender {

    MALE("Male", "male", 4),
    FEMALE("Female", "female", 3);

    private final String displayName;
    private final String layerTag;
    private final int armPixels;

    Gender(String displayName, String layerTag, int armPixels) {
        this.displayName = displayName;
        this.layerTag = layerTag;
        this.armPixels = armPixels;
    }

    public String displayName() {
        return displayName;
    }

    public String layerTag() {
        return layerTag;
    }

    public int armPixels() {
        return armPixels;
    }

    public Gender other() {
        return this == MALE ? FEMALE : MALE;
    }

    /** Parses {@code male}/{@code female}; missing input falls back to {@link #MALE}. */
    public static Gender parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return MALE;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "male", "m" -> MALE;
            case "female", "f" -> FEMALE;
            default -> throw new IllegalArgumentException(
                    "Unknown gender '" + raw + "': expected 'male' or 'female'");
        };
    }
}
