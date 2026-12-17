package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;

class WiderHiddenTransplantTest {
    private final GameConfig config = new GameConfig();

    @Test
    void widerHiddenLayerPlaysExactlyLikeTheOriginal() {
        NeuralNetwork<?> trained = BundledNetwork.load(BundledNetwork.BEFORE_AIMING).orElseThrow();
        NeuralNetwork<?> wider = NetworkFactory.create(12, InputSet.TARGET, config);
        double[] weights = NetworkFactory.transplant(trained, wider, new Random(3), 1.0);
        assertEquals(wider.getWeights().length, weights.length);
        wider.setWeights(weights);

        BrickBreakerEngine a = new BrickBreakerEngine(config);
        BrickBreakerEngine b = new BrickBreakerEngine(config);
        a.reset(5);
        b.reset(5);
        NeuralController original = new NeuralController(trained);
        NeuralController grown = new NeuralController(wider);
        for (int i = 0; i < 3000 && !a.isOver(); i++) {
            assertEquals(original.decide(a), grown.decide(b), "step " + i);
            a.step(original.decide(a));
            b.step(grown.decide(b));
        }
        assertEquals(a.score(), b.score());
    }

    @Test
    void newHiddenNeuronsGetRandomInputWeights() {
        NeuralNetwork<?> trained = BundledNetwork.load(BundledNetwork.BEFORE_AIMING).orElseThrow();
        NeuralNetwork<?> wider = NetworkFactory.create(12, InputSet.TARGET, config);
        double[] weights = NetworkFactory.transplant(trained, wider, new Random(3), 1.0);
        long nonZero = java.util.Arrays.stream(weights).filter(w -> w != 0).count();
        // 8 old hidden neurons x 7 (6 inputs + bias) + 3 outputs x 9 = 83 old weights; new neurons add more.
        assertTrue(nonZero > 83, "new hidden neurons should have random input weights");
    }
}
