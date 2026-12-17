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
        // Standing still: the ball goes straight up and down the middle column (9 columns, so the
        // middle is a brick, not a seam), clearing it, then only bounces between paddle and top wall.
        final Controller standStill = game -> Action.NONE;
        GameConfig centred = new GameConfig();
        centred.randomPaddleStart = false;
        centred.randomServeAngle = false;
        centred.brickChance = 1;
        centred.brickColumns = 9;
        Evaluation e = new FitnessEvaluator(new BrickBreakerEngine(centred)).play(standStill, 0);

        assertEquals(Evaluation.StopReason.NO_PROGRESS, e.stopReason());
        assertEquals(centred.brickRows, e.bricksHit(), "the middle column");
        assertTrue(e.paddleHits() >= new TrainingRules().maxPaddleHitsWithoutBrick);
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
    void sameSeedSameGame() {
        Controller standStill = game -> Action.NONE;
        FitnessEvaluator evaluator = new FitnessEvaluator(new BrickBreakerEngine());
        assertEquals(evaluator.play(standStill, 5), evaluator.play(standStill, 5));
    }

    @Test
    void scoreIsAverageOverGames() {
        Evaluation a = new Evaluation(Evaluation.fitness(2, 4), 2, 4, 1, 100, Evaluation.StopReason.OUT_OF_LIVES);
        Evaluation b = new Evaluation(Evaluation.fitness(4, 6), 4, 6, 0, 100, Evaluation.StopReason.NO_PROGRESS);
        Score score = Score.of(List.of(a, b));
        assertEquals((240 + 460) / 2.0, score.fitness(), 1e-9);
        assertEquals(3, score.bricksHit(), 1e-9);
        assertEquals(5, score.paddleHits(), 1e-9);
    }

    @Test
    void championIsOneOfTheGenerationWinners() {
        GaConfig ga = smallRun();
        TrainingResult result = train(ga);
        assertEquals(ga.generations, result.history().size());
        double[] winner = result.history().get(result.championGeneration() - 1).bestWeights();
        assertArrayEquals(winner, result.champion());
        assertEquals(ga.validationGames, result.championScore().games().size());
    }

    @Test
    void savedChampionLoadsAndPlaysTheSame(@TempDir File dir) {
        GaConfig ga = smallRun();
        TrainingResult result = train(ga);
        String file = new File(dir, "best.nnet").getPath();
        GeneticTrainer.toNetwork(result.champion(), ga.hiddenNeurons).save(file);

        NeuralController original = new NeuralController(GeneticTrainer.toNetwork(result.champion(), ga.hiddenNeurons));
        NeuralController loaded = new NeuralController(NeuralNetwork.createFromFile(file));
        FitnessEvaluator evaluator = new FitnessEvaluator(new BrickBreakerEngine());
        for (long seed = 0; seed < 5; seed++) {
            assertEquals(evaluator.play(original, seed), evaluator.play(loaded, seed));
        }
    }

    @Test
    void sameSeedTrainsTheSameNetworks() {
        assertArrayEquals(train(smallRun()).champion(), train(smallRun()).champion());
    }

    @Test
    void bundledNetworkLoadsAndPlays() {
        NeuralNetwork<?> net = BundledNetwork.load().orElseThrow();
        Evaluation e = new FitnessEvaluator(new BrickBreakerEngine()).play(new NeuralController(net), 1);
        assertTrue(e.bricksHit() > 0);
    }

    private static GaConfig smallRun() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 40;
        ga.generations = 4;
        ga.eliteCount = 2;
        ga.gamesPerNetwork = 2;
        ga.validationGames = 5;
        ga.saveBestTo = null;
        return ga;
    }

    private static TrainingResult train(GaConfig ga) {
        return new GeneticTrainer(ga, new GameConfig()).train(stats -> { });
    }
}
