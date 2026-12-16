package morltal.being.uv;

import morltal.being.layer.PixelData;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UvQuadTest {

    @Test
    void sizeIsHalfOpen() {
        UvQuad quad = UvQuad.of(2, 4, 6, 10);
        assertEquals(4, quad.width());
        assertEquals(6, quad.height());
    }

    @Test
    void rejectsDegenerateRectangles() {
        assertThrows(IllegalArgumentException.class, () -> UvQuad.of(4, 4, 4, 8));
        assertThrows(IllegalArgumentException.class, () -> UvQuad.of(4, 8, 8, 4));
    }

    @Test
    void rejectsRectanglesOutsideTheAtlas() {
        assertThrows(IllegalArgumentException.class, () -> UvQuad.of(0, 0, 65, 8));
        assertThrows(IllegalArgumentException.class, () -> UvQuad.of(-1, 0, 8, 8));
    }

    @Test
    void nearestNeighbourPicksTheLeftEdgeOnASinglePixelTarget() {
        UvQuad quad = UvQuad.of(8, 8, 16, 16);
        assertEquals(8, quad.sourceX(0, 1));
        assertEquals(8, quad.sourceY(0, 1));
    }

    @Test
    void nearestNeighbourStaysInsideTheSource() {
        UvQuad quad = UvQuad.of(0, 0, 4, 4);
        for (int column = 0; column < 3; column++) {
            assertEquals(column * 4 / 3, quad.sourceX(column, 3));
        }
        assertEquals(3, quad.sourceX(99, 3));
    }
}
