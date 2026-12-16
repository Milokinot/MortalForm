package morltal.being.custom;

import morltal.being.layer.LayerCategory;
import morltal.being.layer.LayerDef;
import morltal.being.layer.LayerRegistry;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides which layers a gender may use.
 *
 * <p>The rule is a path convention, deliberately: it lives in the tree, not in a second config
 * file that can drift from it.
 *
 * <pre>
 *   male/genetic/sobrancelha       → male bodies only
 *   female/roupas-inferiores/sutia → female bodies only
 * </pre>
 *
 * <p>Gender is the root of the folder tree, so this is structural rather than a filter over a
 * flat list — but the check stays a path-prefix read, because that is what makes the overlay
 * pass cheap.
 *
 * <p>Two levels of selection:
 * <ul>
 *   <li>{@link #belongsTo} — everything drawn on this body, body layers included. This is
 *       what the overlay pass composites.</li>
 *   <li>{@link #clothesFor} — garments only, for the panel's list. A body layer is not a
 *       garment and has no business being offered as one.</li>
 * </ul>
 */
public final class GenderFilter {

    private GenderFilter() {
    }

    /** True when {@code def} is drawn on this gender's body, in any category. */
    public static boolean belongsTo(LayerDef def, Gender gender) {
        if (def == null || gender == null) {
            return false;
        }
        String first = firstSegment(def.key().path());
        if (Gender.MALE.layerTag().equals(first)) {
            return gender == Gender.MALE;
        }
        if (Gender.FEMALE.layerTag().equals(first)) {
            return gender == Gender.FEMALE;
        }
        return true;
    }

    /** True when {@code def} is a garment this gender may wear. */
    public static boolean appliesTo(LayerDef def, Gender gender) {
        return belongsTo(def, gender) && def.key().category() == LayerCategory.CLOTHES;
    }

    /** Everything drawn on this body — body layers first, then garments. Registry draw order. */
    public static List<LayerDef> wornFor(LayerRegistry registry, Gender gender) {
        return select(registry, gender, true);
    }

    /** Garments only, in registry draw order. */
    public static List<LayerDef> clothesFor(LayerRegistry registry, Gender gender) {
        return select(registry, gender, false);
    }

    private static List<LayerDef> select(LayerRegistry registry, Gender gender, boolean includeBody) {
        if (registry == null) {
            return List.of();
        }
        List<LayerDef> selected = new ArrayList<>();
        for (LayerDef def : registry.ordered()) {
            if (!belongsTo(def, gender)) {
                continue;
            }
            if (!includeBody && def.key().category() != LayerCategory.CLOTHES) {
                continue;
            }
            selected.add(def);
        }
        return List.copyOf(selected);
    }

    /** Human-readable garment name: the last path segment without its sort number. */
    public static String garmentName(LayerDef def) {
        String path = def.key().path();
        int slash = path.lastIndexOf('/');
        String segment = slash < 0 ? path : path.substring(slash + 1);
        int dash = segment.indexOf('-');
        if (dash > 0 && segment.substring(0, dash).chars().allMatch(Character::isDigit)) {
            return segment.substring(dash + 1);
        }
        return segment;
    }

    private static String firstSegment(String path) {
        int slash = path.indexOf('/');
        return slash < 0 ? path : path.substring(0, slash);
    }
}
