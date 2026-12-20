package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.GameConfig;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;

class LandingPretrainerTest {
    private final GameConfig config = new GameConfig();

    @Test
    void practiceDataIsLabelledWithLandingPoint() {
        List<double[]> xs = new ArrayList<>();
        List<double[]> ys = new ArrayList<>();
        LandingPretrainer.collect(InputSet.TARGET, 5, 1, config, xs, ys);
        assertTrue(xs.size() > 100);
        assertEquals(xs.size(), ys.size());
        for (double[] y : ys) {
            assertTrue(y[0] >= -1 && y[0] <= 1);
        }
        assertEquals(InputSet.TARGET.size(config), xs.get(0).length, "raw inputs only, no landing input");
    }

    @Test
    void playerGetsPracticedHiddenLayerAndThreeOutputs() {
        NeuralNetwork<?> player = LandingPretrainer.pretrain(InputSet.TARGET, 6, 10, 5, 0.01, 1, config, false);
        assertEquals(InputSet.TARGET.size(config), player.getInputsCount());
        assertEquals(NetworkFactory.OUTPUTS, player.getOutputsCount());
        assertEquals(NetworkFactory.weightCount(6, InputSet.TARGET, config), player.getWeights().length);
    }
}
