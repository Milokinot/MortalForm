package morltal.being.client.render;

import morltal.being.MortalForm;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Says why the chest is or is not being drawn, <em>when the answer changes</em>.
 *
 * <p>A feature renderer's early returns are invisible by design: the frame looks fine, the log
 * is silent, and "it does not show up" is the whole bug report. The first version of this class
 * logged each reason once per game session, which solved the noise problem and created a worse
 * one: if the chest drew, then stopped drawing for a reason that had already been reported, the
 * log said nothing at all. That is exactly how a working chest turned into a silent one.
 *
 * <p>So the rule is per-entity state, not per-session memory: log when an entity's outcome
 * differs from the previous frame. A body that draws every frame produces one line, ever. A body
 * that stops drawing produces exactly one new line, immediately.
 *
 * <p>Deliberately not a general logger. It is a checklist of the specific ways this feature can
 * decline to draw, so "the last line for entity 12 says NO_TEXTURE" is a complete diagnosis.
 */
final class ChestDebug {

    /** Everything the chest feature can do: draw, or fail for one of these reasons. */
    enum Skip {
        NO_HOLDER,
        NO_SKIN_STATE,
        NOT_SLIM,
        DISABLED,
        FLAT,
        NO_TEXTURE,
        NO_MODEL,
        /** Not a skip: the marker that the body was drawn. */
        DRAWN
    }

    /** Above this many tracked bodies the map is dropped rather than grown without limit. */
    private static final int MAX_ENTITIES = 512;

    /** Transitions are rare, so this only ever trips on a pathological flicker. */
    private static final int MAX_LINES = 256;

    private static final Map<Integer, Skip> LAST = new ConcurrentHashMap<>();
    private static final AtomicInteger LINES = new AtomicInteger();

    private ChestDebug() {
    }

    /** Records that this entity was skipped, logging it only if that is news. */
    static void skip(int entityId, Skip reason, Object detail) {
        report(entityId, reason, detail);
    }

    /** Records that this entity got a chest, logging it only if that is news. */
    static void drawn(int entityId, Object detail) {
        report(entityId, Skip.DRAWN, detail);
    }

    private static void report(int entityId, Skip reason, Object detail) {
        if (LAST.size() > MAX_ENTITIES) {
            LAST.clear();
        }
        Skip previous = LAST.put(entityId, reason);
        if (previous == reason) {
            return;
        }
        if (LINES.incrementAndGet() > MAX_LINES) {
            return;
        }
        if (reason == Skip.DRAWN) {
            MortalForm.LOGGER.info("Chest layer drawn for entity {}: {}", entityId, detail);
        } else {
            MortalForm.LOGGER.info("Chest layer paused for entity {} ({}): {}",
                    entityId, reason, detail);
        }
    }

    /** Forgets everything. Called on resource reload so a changed pack re-announces itself. */
    static void reset() {
        LAST.clear();
        LINES.set(0);
    }
}
