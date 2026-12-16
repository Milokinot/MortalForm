package morltal.being.breast;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BreastMotionTest {

    private static final float DT = 1.0F / 20.0F;

    @Test
    void restStaysAtRest() {
        BreastMotion.State state = BreastMotion.State.REST;
        for (int i = 0; i < 20; i++) {
            state = BreastMotion.step(state, 0, 0.5F, 0.5F, DT);
        }
        assertTrue(state.isResting());
    }

    @Test
    void settlesBackToRestAfterAPush() {
        BreastMotion.State state = new BreastMotion.State(0.8F, 0, 0, 0);
        for (int i = 0; i < 200; i++) {
            state = BreastMotion.step(state, 0, 0.5F, 0.5F, DT);
        }
        assertTrue(Math.abs(state.offsetY()) < 0.01F, "did not settle: " + state.offsetY());
    }

    @Test
    void driveMovesTheChestDown() {
        BreastMotion.State state = BreastMotion.State.REST;
        for (int i = 0; i < 10; i++) {
            state = BreastMotion.step(state, 1.0F, 0.5F, 0.5F, DT);
        }
        assertTrue(state.offsetY() > 0, "positive drive must push down: " + state.offsetY());
    }

    @Test
    void displacementIsAlwaysBounded() {
        BreastMotion.State state = BreastMotion.State.REST;
        for (int i = 0; i < 500; i++) {
            state = BreastMotion.step(state, 8.0F, 1.0F, 1.0F, DT);
            assertTrue(Math.abs(state.offsetY()) <= BreastMotion.MAX_OFFSET);
            assertTrue(Math.abs(state.offsetZ()) <= BreastMotion.MAX_OFFSET);
            assertTrue(Math.abs(state.velocityY()) <= BreastMotion.MAX_SPEED);
        }
    }

    @Test
    void aStalledFrameCannotExplodeTheSpring() {
        BreastMotion.State state = new BreastMotion.State(1.0F, 1.0F, 10.0F, 10.0F);
        BreastMotion.State next = BreastMotion.step(state, 1.0F, 1.0F, 1.0F, 10.0F);

        assertTrue(Math.abs(next.offsetY()) <= BreastMotion.MAX_OFFSET);
        assertTrue(Math.abs(next.offsetZ()) <= BreastMotion.MAX_OFFSET);
    }

    @Test
    void floppierTakesLongerToSettle() {
        BreastMotion.State stiff = new BreastMotion.State(1.0F, 0, 0, 0);
        BreastMotion.State soft = new BreastMotion.State(1.0F, 0, 0, 0);

        for (int i = 0; i < 8; i++) {
            stiff = BreastMotion.step(stiff, 0, 0.5F, 0.0F, DT);
            soft = BreastMotion.step(soft, 0, 0.5F, 1.0F, DT);
        }
        assertTrue(Math.abs(soft.offsetY()) > Math.abs(stiff.offsetY()),
                "soft=" + soft.offsetY() + " stiff=" + stiff.offsetY());
    }

    @Test
    void nullStateIsRestTolerant() {
        assertEquals(BreastMotion.State.REST, BreastMotion.step(null, 0, 0, 0, DT));
    }
}
