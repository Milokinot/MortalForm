package morltal.being.uv;

import java.util.Locale;

/**
 * The UV layouts a chest can wear.
 *
 * <p>A preset is a named answer to "where do these pixels come from". It exists because the
 * honest default is not obvious:
 *
 * <ul>
 *   <li>{@link #SKIN} reads the face. It is always skin, even when the body is fully dressed,
 *       so the chest matches the person instead of the outfit.</li>
 *   <li>{@link #TORSO} reads the torso. The chest then inherits whatever the torso wears —
 *       a shirt, a jacket, a swimsuit — including its shading and folds.</li>
 * </ul>
 *
 * <p>{@code TORSO} is the default because a clothed chest that matches the clothes looks
 * intentional; a skin-coloured chest over a winter coat looks like a bug. Both are one button
 * apart in the panel for exactly that reason.
 */
public enum UvPreset {

    /** Sample the torso: the chest wears the outfit. */
    TORSO("Torso", UvLayout.TORSO),

    /** Sample the face: the chest is skin, whatever the body wears. */
    SKIN("Skin", UvLayout.SKIN);

    private final String label;
    private final UvLayout layout;

    UvPreset(String label, UvLayout layout) {
        this.label = label;
        this.layout = layout;
    }

    public String label() {
        return label;
    }

    public UvLayout layout() {
        return layout;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public UvPreset next() {
        UvPreset[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    /** Lenient parse: unknown or missing input falls back to {@link #TORSO}. */
    public static UvPreset parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return TORSO;
        }
        for (UvPreset preset : values()) {
            if (preset.id().equalsIgnoreCase(raw.trim())) {
                return preset;
            }
        }
        return TORSO;
    }
}
