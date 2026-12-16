package morltal.being.client.custom;

import morltal.being.breast.BreastShape;
import morltal.being.custom.Gender;
import morltal.being.uv.UvPreset;

/**
 * The local player's MF choices.
 *
 * <p>Immutable: the store swaps one value for another and saves. That makes "changed" a
 * single reference comparison and leaves no window where two fields disagree.
 *
 * @param gender        body shape; drives arm width and which clothes are allowed
 * @param breastEnabled whether the optional chest layer is drawn on the female model
 * @param shape         the five numbers the chest geometry is built from
 * @param physics       whether the chest follows the body with a spring
 * @param uvPreset      where the chest gets its pixels: the outfit or the skin
 */
public record Customization(Gender gender, boolean breastEnabled, BreastShape shape,
                            boolean physics, UvPreset uvPreset) {

    public static final Customization DEFAULT =
            new Customization(Gender.MALE, true, BreastShape.DEFAULT, true, UvPreset.TORSO);

    public Customization {
        if (gender == null) {
            throw new IllegalArgumentException("gender is required");
        }
        if (shape == null) {
            shape = BreastShape.DEFAULT;
        }
        if (uvPreset == null) {
            uvPreset = UvPreset.TORSO;
        }
    }

    public Customization withGender(Gender next) {
        return new Customization(next, breastEnabled, shape, physics, uvPreset);
    }

    public Customization withBreastEnabled(boolean enabled) {
        return new Customization(gender, enabled, shape, physics, uvPreset);
    }

    public Customization withShape(BreastShape next) {
        return new Customization(gender, breastEnabled, next, physics, uvPreset);
    }

    public Customization withPhysics(boolean enabled) {
        return new Customization(gender, breastEnabled, shape, enabled, uvPreset);
    }

    public Customization withUvPreset(UvPreset next) {
        return new Customization(gender, breastEnabled, shape, physics, next);
    }
}
