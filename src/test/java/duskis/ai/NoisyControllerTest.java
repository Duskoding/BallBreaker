package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NoisyControllerTest {
    private final BrickBreakerEngine game = new BrickBreakerEngine();

    @Test
    void zeroNoiseNeverChangesTheMove() {
        NoisyController c = new NoisyController(g -> Action.LEFT, 0, 1);
        for (int i = 0; i < 1000; i++) {
            assertEquals(Action.LEFT, c.decide(game));
        }
    }

    @Test
    void noiseReplacesAboutThatShareOfMoves() {
        NoisyController c = new NoisyController(g -> Action.LEFT, 0.3, 1);
        Map<Action, Integer> counts = new EnumMap<>(Action.class);
        int n = 30_000;
        for (int i = 0; i < n; i++) {
            counts.merge(c.decide(game), 1, Integer::sum);
        }
        // 70% kept + a third of the 30% random picks land on LEFT anyway.
        double left = counts.get(Action.LEFT) / (double) n;
        assertEquals(0.8, left, 0.02);
        assertEquals(0.1, counts.get(Action.RIGHT) / (double) n, 0.02);
        assertEquals(0.1, counts.get(Action.NONE) / (double) n, 0.02);
    }

    @Test
    void sameSeedSameNoise() {
        NoisyController a = new NoisyController(g -> Action.NONE, 0.5, 42);
        NoisyController b = new NoisyController(g -> Action.NONE, 0.5, 42);
        for (int i = 0; i < 500; i++) {
            assertTrue(a.decide(game) == b.decide(game));
        }
    }
}
