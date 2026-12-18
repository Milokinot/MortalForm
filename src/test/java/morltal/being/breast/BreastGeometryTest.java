package morltal.being.breast;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BreastGeometryTest {

    @Test
    void theTwoBoxesAreMirrorImages() {
        BreastGeometry.Pair pair = BreastGeometry.of(BreastShape.DEFAULT);

        assertEquals(pair.left().width(), pair.right().width(), 1e-6F);
        assertEquals(pair.left().height(), pair.right().height(), 1e-6F);
        assertEquals(pair.left().depth(), pair.right().depth(), 1e-6F);
        assertEquals(-pair.left().x(), pair.right().x(), 1e-6F);
        assertEquals(pair.left().y(), pair.right().y(), 1e-6F);
        assertEquals(-pair.left().yawRadians(), pair.right().yawRadians(), 1e-6F);
        assertEquals(pair.left().pitchRadians(), pair.right().pitchRadians(), 1e-6F);
    }

    @Test
    void biggerMeansWiderTallerAndDeeper() {
        BreastGeometry.Box small = BreastGeometry.of(BreastShape.of(0.2, 0, 0, 0.5, 0)).left();
        BreastGeometry.Box large = BreastGeometry.of(BreastShape.of(0.9, 0, 0, 0.5, 0)).left();

        assertTrue(large.width() > small.width());
        assertTrue(large.height() > small.height());
        assertTrue(large.depth() > small.depth());
    }

    @Test
    void separationBringsTheBoxesTogether() {
        float apart = BreastGeometry.of(BreastShape.of(0.5, -1, 0, 0.5, 0)).left().x();
        float neutral = BreastGeometry.of(BreastShape.of(0.5, 0, 0, 0.5, 0)).left().x();
        float together = BreastGeometry.of(BreastShape.of(0.5, 1, 0, 0.5, 0)).left().x();

        assertTrue(apart > neutral);
        assertTrue(together < neutral);
        assertTrue(together >= BreastGeometry.MIN_GAP / 2.0F);
    }

    @Test
    void heightMovesTheBoxesUpAndDown() {
        float low = BreastGeometry.of(BreastShape.of(0.5, 0, -1, 0.5, 0)).left().y();
        float high = BreastGeometry.of(BreastShape.of(0.5, 0, 1, 0.5, 0)).left().y();

        assertTrue(low > high, "y grows downward, so a low chest has a larger y");
    }

    @Test
    void depthStartsAtTheTorsoFrontAndGrowsForward() {
        BreastGeometry.Box box = BreastGeometry.of(BreastShape.of(0.5, 0, 0, 1, 0)).left();

        assertEquals(BreastGeometry.TORSO_FRONT, box.z() + box.depth(), 1e-6F);
        assertTrue(box.z() < BreastGeometry.TORSO_FRONT);
    }

    @Test
    void cleavageTurnsTheBoxesOutward() {
        BreastGeometry.Pair flat = BreastGeometry.of(BreastShape.of(0.5, 0, 0, 0.5, 0));
        BreastGeometry.Pair deep = BreastGeometry.of(BreastShape.of(0.5, 0, 0, 0.5, 1));

        assertTrue(Math.abs(deep.left().yawRadians()) > Math.abs(flat.left().yawRadians()));
        assertEquals(-flat.left().yawRadians(), flat.right().yawRadians(), 1e-6F);
    }

    @Test
    void theBoxesStayInsideTheTorsoWidth() {
        BreastGeometry.Pair pair = BreastGeometry.of(BreastShape.of(1, -1, 0, 1, 1));
        float outer = pair.left().x() + pair.left().width();

        assertTrue(outer <= 4.0F, "a box past x=4 sticks out of the torso: " + outer);
    }

    @Test
    void physicsOffsetsShiftTheBoxes() {
        BreastGeometry.Box rest = BreastGeometry.of(BreastShape.DEFAULT).left();
        BreastGeometry.Box pushed = BreastGeometry.of(BreastShape.DEFAULT, 0.5F, 0.25F).left();

        assertEquals(rest.y() + 0.5F, pushed.y(), 1e-6F);
        assertEquals(rest.z() + 0.25F, pushed.z(), 1e-6F);
    }

    @Test
    void shapeClampsOutOfRangeValues() {
        BreastShape shape = BreastShape.of(7, -9, 12, -3, 4);

        assertEquals(BreastShape.MAX_SIZE, shape.size(), 1e-9);
        assertEquals(BreastShape.MIN_SEPARATION, shape.separation(), 1e-9);
        assertEquals(BreastShape.MAX_HEIGHT, shape.height(), 1e-9);
        assertEquals(BreastShape.MIN_DEPTH, shape.depth(), 1e-9);
        assertEquals(BreastShape.MAX_CLEAVAGE, shape.cleavage(), 1e-9);
    }

    @Test
    void zeroSizeIsFlatAndNotDrawn() {
        assertTrue(BreastShape.of(0, 0, 0, 0, 0).isFlat());
        assertFalse(BreastShape.DEFAULT.isFlat());
    }
}
