package morltal.being.uv;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * One complete set of UV quads: which skin pixels each face of a box reads from.
 *
 * <p>A layout is not geometry. It never changes a box's size or position — only where its
 * pixels come from. That separation is what lets a pack repaint a chest without touching the
 * model, and what lets the model grow without invalidating every texture ever made for it.
 *
 * <p>Missing faces are allowed and mean "leave this face transparent". A layout with only
 * {@link UvFace#NORTH} is a flat plastic plate, which is sometimes exactly what a placeholder
 * garment wants.
 */
public final class UvLayout {

    /** The layout Minecraft's own skin atlas describes for a torso: every face, standard rects. */
    public static final UvLayout TORSO = new UvLayout(Map.of(
            UvFace.NORTH, UvQuad.of(20, 20, 28, 32),
            UvFace.EAST, UvQuad.of(28, 20, 32, 32),
            UvFace.WEST, UvQuad.of(16, 20, 20, 32),
            UvFace.SOUTH, UvQuad.of(32, 20, 40, 32),
            UvFace.UP, UvQuad.of(20, 16, 28, 20),
            UvFace.DOWN, UvQuad.of(28, 16, 36, 20)));

    /** Face, cheeks and chin: the only reliable skin pixels on a player who is fully dressed. */
    public static final UvLayout SKIN = uniform(UvQuad.of(8, 11, 15, 15));

    private final Map<UvFace, UvQuad> quads;

    public UvLayout(Map<UvFace, UvQuad> quads) {
        EnumMap<UvFace, UvQuad> copy = new EnumMap<>(UvFace.class);
        if (quads != null) {
            copy.putAll(quads);
        }
        this.quads = Collections.unmodifiableMap(copy);
    }

    /** The same quad on every face. */
    public static UvLayout uniform(UvQuad quad) {
        EnumMap<UvFace, UvQuad> all = new EnumMap<>(UvFace.class);
        for (UvFace face : UvFace.values()) {
            all.put(face, quad);
        }
        return new UvLayout(all);
    }

    public static UvLayout of(UvFace face, UvQuad quad) {
        return new UvLayout(Map.of(face, quad));
    }

    public UvQuad get(UvFace face) {
        return quads.get(face);
    }

    public boolean has(UvFace face) {
        return quads.containsKey(face);
    }

    public Map<UvFace, UvQuad> quads() {
        return quads;
    }

    public UvLayout with(UvFace face, UvQuad quad) {
        EnumMap<UvFace, UvQuad> next = new EnumMap<>(quads);
        next.put(face, quad);
        return new UvLayout(next);
    }

    /** True when every face has a quad. */
    public boolean isComplete() {
        return quads.size() == UvFace.values().length;
    }

    @Override
    public String toString() {
        return "UvLayout[" + quads.size() + " face(s)]";
    }
}
