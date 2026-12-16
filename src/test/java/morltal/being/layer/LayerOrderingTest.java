package morltal.being.layer;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LayerOrderingTest {

    private static LayerDef def(LayerCategory category, String path, int order) {
        return new LayerDef(LayerKey.of(category, path), order, LayerTier.X32, LayerTier.X32,
                Set.of(LayerTier.X32), List.of("01"));
    }

    private static List<String> paths(List<LayerDef> ordered) {
        return ordered.stream().map(def -> def.key().path()).toList();
    }

    @Test
    void parentDrawsBeforeChildAndSiblingsSortByName() {
        List<LayerDef> defs = List.of(
                def(LayerCategory.BODY, "torso/upper", 0),
                def(LayerCategory.BODY, "head", 0),
                def(LayerCategory.BODY, "torso", 0),
                def(LayerCategory.BODY, "torso/lower", 0)
        );

        assertEquals(List.of("head", "torso", "torso/lower", "torso/upper"),
                paths(LayerOrdering.order(defs)));
    }

    @Test
    void explicitOrderBeatsAlphabeticalAmongSiblings() {
        List<LayerDef> defs = List.of(
                def(LayerCategory.BODY, "head", 5),
                def(LayerCategory.BODY, "torso", 1),
                def(LayerCategory.BODY, "torso/upper", 0)
        );

        assertEquals(List.of("torso", "torso/upper", "head"), paths(LayerOrdering.order(defs)));
    }

    @Test
    void parentAlwaysDrawsBeforeChildEvenWhenChildHasLowerOrder() {
        List<LayerDef> defs = List.of(
                def(LayerCategory.BODY, "torso/upper", -100),
                def(LayerCategory.BODY, "torso", 10)
        );

        assertEquals(List.of("torso", "torso/upper"), paths(LayerOrdering.order(defs)),
                "depth-first wins over sibling order across levels");
    }

    @Test
    void categoryRankDominatesEverything() {
        List<LayerDef> defs = List.of(
                def(LayerCategory.CLOTHES, "coat", 0),
                def(LayerCategory.GENDER, "chest", 0),
                def(LayerCategory.BODY, "torso", 0)
        );

        assertEquals(List.of("torso", "chest", "coat"), paths(LayerOrdering.order(defs)));
    }

    @Test
    void groupingSegmentsAreTraversedButNotEmitted() {
        List<LayerDef> defs = List.of(
                def(LayerCategory.GENDER, "chest/upper", 0),
                def(LayerCategory.BODY, "torso", 0)
        );

        List<LayerDef> ordered = LayerOrdering.order(defs);
        assertEquals(List.of("torso", "chest/upper"), paths(ordered));
        assertEquals(2, ordered.size(), "the grouping node 'chest' has no def and must not appear");
    }

    @Test
    void sameOrderFallsBackToNameSoOutputIsDeterministic() {
        List<LayerDef> defs = new ArrayList<>(List.of(
                def(LayerCategory.BODY, "z_layer", 3),
                def(LayerCategory.BODY, "a_layer", 3),
                def(LayerCategory.BODY, "m_layer", 3)
        ));

        List<String> expected = List.of("a_layer", "m_layer", "z_layer");
        assertEquals(expected, paths(LayerOrdering.order(defs)));

        Random random = new Random(42);
        for (int i = 0; i < 20; i++) {
            Collections.shuffle(defs, random);
            assertEquals(expected, paths(LayerOrdering.order(defs)),
                    "input order must not leak into draw order");
        }
    }

    @Test
    void conflictingDefinitionsForTheSameKeyAreRejected() {
        LayerDef a = def(LayerCategory.BODY, "torso", 0);
        LayerDef b = def(LayerCategory.BODY, "torso", 99);

        assertThrows(IllegalStateException.class, () -> LayerOrdering.order(List.of(a, b)));
    }

    @Test
    void emptyInputProducesEmptyOrder() {
        assertTrue(LayerOrdering.order(List.of()).isEmpty());
    }
}
