package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import java.io.File;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.neuroph.core.NeuralNetwork;

class GeneticTrainerTest {

    @Test
    void strongestOutputPicksTheMove() {
        assertEquals(Action.LEFT, NeuralController.toAction(new double[] {0.9, 0.1, -0.5}));
        assertEquals(Action.RIGHT, NeuralController.toAction(new double[] {0.1, 0.9, -0.5}));
        assertEquals(Action.NONE, NeuralController.toAction(new double[] {0.1, 0.2, 0.3}));
    }

    @Test
    void fitnessIsHundredPerBrickAndTenPerPaddleHit() {
        assertEquals(3 * 100 + 7 * 10, Evaluation.fitness(3, 7));
    }

    @Test
    void stopsAfterFivePaddleHitsWithoutBreakingBrick() {
        // Standing still: the ball goes straight up and down the middle, clearing the two columns it
        // overlaps, then only bounces between the paddle and the top wall.
        Controller standStill = game -> Action.NONE;
        Evaluation e = new FitnessEvaluator(new BrickBreakerEngine()).play(standStill);

        assertEquals(Evaluation.StopReason.NO_PROGRESS, e.stopReason());
        assertEquals(12, e.bricksHit(), "the two middle columns");
        assertTrue(e.paddleHits() >= FitnessEvaluator.MAX_PADDLE_HITS_WITHOUT_BRICK);
        assertEquals(Evaluation.fitness(e.bricksHit(), e.paddleHits()), e.fitness());
    }

    @Test
    void networkWeightsRoundTrip() {
        int genes = NetworkFactory.weightCount(8);
        double[] genome = new double[genes];
        for (int i = 0; i < genes; i++) {
            genome[i] = i * 0.01 - 0.4;
        }
        NeuralNetwork<?> net = GeneticTrainer.toNetwork(genome, 8);
        Double[] back = net.getWeights();
        for (int i = 0; i < genes; i++) {
            assertEquals(genome[i], back[i], 1e-12);
        }
    }

    @Test
    void savedNetworkLoadsAndPlaysTheSame(@TempDir File dir) {
        GaConfig ga = smallRun();
        GenerationStats last = trainQuietly(ga).get(ga.generations - 1);
        String file = new File(dir, "best.nnet").getPath();
        GeneticTrainer.toNetwork(last.bestWeights(), ga.hiddenNeurons).save(file);

        NeuralController loaded = new NeuralController(NeuralNetwork.createFromFile(file));
        Evaluation replay = new FitnessEvaluator(new BrickBreakerEngine()).play(loaded);
        assertEquals(last.best(), replay);
    }

    @Test
    void bestFitnessNeverDropsBecauseOfElitism() {
        List<GenerationStats> history = trainQuietly(smallRun());
        for (int i = 1; i < history.size(); i++) {
            assertTrue(history.get(i).best().fitness() >= history.get(i - 1).best().fitness());
        }
    }

    @Test
    void sameSeedTrainsTheSameNetworks() {
        List<GenerationStats> a = trainQuietly(smallRun());
        List<GenerationStats> b = trainQuietly(smallRun());
        assertArrayEquals(a.get(a.size() - 1).bestWeights(), b.get(b.size() - 1).bestWeights());
    }

    private static GaConfig smallRun() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 40;
        ga.generations = 4;
        ga.eliteCount = 2;
        ga.saveBestTo = null;
        return ga;
    }

    private static List<GenerationStats> trainQuietly(GaConfig ga) {
        return new GeneticTrainer(ga, new GameConfig()).train(stats -> { });
    }
}
