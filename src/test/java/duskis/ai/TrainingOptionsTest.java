package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import org.junit.jupiter.api.Test;

class TrainingOptionsTest {
    private final GameConfig config = new GameConfig();

    @Test
    void defaultRulesAreTheOriginalOnes() {
        TrainingRules rules = new TrainingRules();
        assertEquals(Evaluation.fitness(7, 3), rules.fitness(7, 3, 2));
        assertEquals(5, rules.maxPaddleHitsWithoutBrick);
    }

    @Test
    void lostLivesCanBePenalised() {
        TrainingRules rules = new TrainingRules();
        rules.pointsPerLifeLost = -200;
        assertEquals(7 * 100 + 3 * 10 - 2 * 200, rules.fitness(7, 3, 2));
    }

    @Test
    void evaluatorCountsMissedBalls() {
        TrainingRules rules = new TrainingRules();
        rules.pointsPerLifeLost = -200;
        // From the centre, run to the left wall: the first serve comes down where the paddle was
        // and is missed. The next serve starts at the wall, where the paddle can't move away, so
        // it bounces straight up and down until the 5-hit rule stops the game.
        GameConfig centred = new GameConfig();
        centred.randomPaddleStart = false;
        centred.randomServeAngle = false;
        centred.brickChance = 1;
        Controller runLeft = game -> Action.LEFT;
        Evaluation e = new FitnessEvaluator(new BrickBreakerEngine(centred), rules).play(runLeft, 0);
        assertEquals(1, e.livesLost());
        assertEquals(Evaluation.StopReason.NO_PROGRESS, e.stopReason());
        assertEquals(rules.fitness(e.bricksHit(), e.paddleHits(), 1), e.fitness());
        assertTrue(e.fitness() < Evaluation.fitness(e.bricksHit(), e.paddleHits()));
    }

    @Test
    void stopLimitIsConfigurable() {
        GameConfig centred = new GameConfig();
        centred.randomPaddleStart = false;
        centred.randomServeAngle = false;
        centred.brickChance = 1;
        centred.brickColumns = 9;
        TrainingRules rules = new TrainingRules();
        rules.maxPaddleHitsWithoutBrick = 20;
        Evaluation e = new FitnessEvaluator(new BrickBreakerEngine(centred), rules).play(game -> Action.NONE, 0);
        assertEquals(Evaluation.StopReason.NO_PROGRESS, e.stopReason());
        assertTrue(e.paddleHits() >= 20);
    }

    @Test
    void inputSetSizes() {
        assertEquals(6, InputSet.BASIC.size(config));
        assertEquals(8, InputSet.TARGET.size(config));
        assertEquals(9, InputSet.TARGET_LANDING.size(config));
        assertEquals(9, InputSet.RAW_LINE.size(config));
        assertEquals(3, InputSet.PADDLE_TO_TARGET.size(config));
        for (InputSet set : InputSet.values()) {
            // Some sets share an input count; a network's label says which one it was built for.
            assertEquals(set, InputSet.forNetwork(NetworkFactory.create(4, set, config), config));
        }
    }

    @Test
    void trainerWorksWithExtraInputs() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 20;
        ga.generations = 2;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 3;
        ga.saveBestTo = null;
        ga.inputSet = InputSet.TARGET;
        TrainingResult r = new GeneticTrainer(ga, config).train(stats -> { });
        NeuralController c = new NeuralController(GeneticTrainer.toNetwork(r.champion(), ga, config));
        Evaluation e = new FitnessEvaluator(new BrickBreakerEngine()).play(c, 1);
        assertTrue(e.steps() > 0);
        assertEquals(8, c.network().getInputsCount());
    }

    @Test
    void removingBrickDoesNotScore() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        int before = game.bricksRemaining();
        game.removeBrick(game.bricks().get(0));
        game.removeBrick(game.bricks().get(0));
        assertEquals(before - 1, game.bricksRemaining(), "removing the same brick twice counts once");
        assertEquals(0, game.score());
    }

    @Test
    void findsWeightsFromExtraInputs() {
        org.neuroph.core.NeuralNetwork<?> net = NetworkFactory.create(8, InputSet.TARGET, config);
        int[] extra = NetworkFactory.weightsFromInputs(net, NetworkFactory.INPUTS);
        assertEquals(8 * 2, extra.length, "each hidden neuron has one weight per target input");

        // Zeroing exactly those weights must make the network ignore the target inputs.
        Double[] boxed = net.getWeights();
        double[] w = new double[boxed.length];
        java.util.Random r = new java.util.Random(1);
        for (int i = 0; i < w.length; i++) {
            w[i] = r.nextDouble() * 2 - 1;
        }
        for (int index : extra) {
            w[index] = 0;
        }
        net.setWeights(w);
        double[] in = new double[InputSet.TARGET.size(config)];
        for (int i = 0; i < NetworkFactory.INPUTS; i++) {
            in[i] = 0.3 + 0.1 * i;
        }
        net.setInput(in);
        net.calculate();
        final double[] before = net.getOutput().clone();
        for (int i = NetworkFactory.INPUTS; i < in.length; i++) {
            in[i] = 1;
        }
        net.setInput(in);
        net.calculate();
        org.junit.jupiter.api.Assertions.assertArrayEquals(before, net.getOutput(), 1e-12);

        // And the original inputs still matter.
        in[0] = 0.9;
        net.setInput(in);
        net.calculate();
        assertTrue(before[0] != net.getOutput()[0] || before[1] != net.getOutput()[1]);
    }

    @Test
    void extraInputWeightsStayZeroThroughCatchDrills() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 20;
        ga.generations = 4;
        ga.drillGenerations = 3;
        ga.drillsPerNetwork = 3;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 2;
        ga.saveBestTo = null;
        ga.mutationRate = 1.0;
        ga.eliteCount = 0;
        ga.inputSet = InputSet.TARGET;
        TrainingResult r = new GeneticTrainer(ga, config).train(stats -> { });
        int[] extra = NetworkFactory.weightsFromInputs(NetworkFactory.create(8, InputSet.TARGET, config),
                NetworkFactory.INPUTS);
        for (int gen = 0; gen < 3; gen++) {
            double[] best = r.history().get(gen).bestWeights();
            for (int index : extra) {
                assertEquals(0.0, best[index], "generation " + (gen + 1) + " weight " + index);
            }
        }
        // The first non-drill generation is bred with mutation, so they change from then on.
        double[] after = r.history().get(3).bestWeights();
        boolean anyChanged = false;
        for (int index : extra) {
            anyChanged |= after[index] != 0.0;
        }
        assertTrue(anyChanged);
    }

    @Test
    void streakStepsAddToFitness() {
        TrainingRules rules = new TrainingRules();
        assertEquals(rules.fitness(5, 3, 0, 2) + 3 * rules.pointsPerTargetStreak, rules.fitness(5, 3, 0, 2, 3));
        rules.pointsPerTargetStreak = 0;
        assertEquals(rules.fitness(5, 3, 0, 2), rules.fitness(5, 3, 0, 2, 3), "0 switches the streak bonus off");
    }
}
