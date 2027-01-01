package duskis.ai.comparison;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.ai.InputSet;
import duskis.ai.NetworkFactory;
import duskis.engine.GameConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;

class ImitationTest {
    private final GameConfig config = new GameConfig();

    @Test
    void handWrittenAimerHitsMostTargets() {
        ImitationTrainer.Test t = ImitationTrainer.test(new AimOracle(), config, 20);
        assertTrue(t.shotAccuracy() > 0.6, "shots on target: " + t.shotAccuracy());
        assertTrue(t.winRate() > 0.9, "wins: " + t.winRate());
    }

    @Test
    void backpropLearnsAndTheNeurophNetworkAgrees() {
        // Learn a simple rule: output 0 high when input 0 > input 1, output 1 high otherwise.
        NeuralNetwork<?> network = NetworkFactory.create(6, InputSet.TARGET, config);
        int n = network.getInputsCount();
        Random random = new Random(4);
        List<double[]> xs = new ArrayList<>();
        List<double[]> ys = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            double[] x = new double[n];
            for (int k = 0; k < n; k++) {
                x[k] = random.nextDouble() * 2 - 1;
            }
            xs.add(x);
            ys.add(x[0] > x[1] ? new double[] {1, -1, -1} : new double[] {-1, 1, -1});
        }
        double error = new Backprop(network).train(xs, ys, 30, 0.02, 1);
        assertTrue(error < 0.5, "error " + error);
        int right = 0;
        for (int i = 0; i < 200; i++) {
            network.setInput(xs.get(i));
            network.calculate();
            double[] out = network.getOutput();
            right += (out[0] > out[1]) == (xs.get(i)[0] > xs.get(i)[1]) ? 1 : 0;
        }
        assertTrue(right > 180, "Neuroph's own forward pass uses the trained weights: " + right + "/200");
    }

    @Test
    void imitationTrainingRuns() {
        ImitationTrainer.Settings s = new ImitationTrainer.Settings();
        s.hidden = 8;
        s.rounds = 1;
        s.epochs = 2;
        s.gamesPerRound = 3;
        s.testGames = 3;
        s.out = null;
        NeuralNetwork<?> network = ImitationTrainer.train(s, config);
        assertEquals(InputSet.TARGET_LANDING.size(config), network.getInputsCount());
    }
}
