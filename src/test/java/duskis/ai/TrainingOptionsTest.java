package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import java.util.List;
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
        assertEquals(7, InputSet.HITS_SINCE_BRICK.size(config));
        assertEquals(6 + config.brickColumns, InputSet.BRICK_COLUMNS.size(config));
        assertEquals(7 + config.brickColumns, InputSet.HITS_AND_COLUMNS.size(config));
        // Two sets can have the same number of inputs, so networks carry their set's name.
        for (InputSet set : InputSet.values()) {
            // Some sets share an input count; a network's label says which one it was built for.
            assertEquals(set, InputSet.forNetwork(NetworkFactory.create(4, set, config), config));
        }
    }

    @Test
    void extraInputsDescribeTheBoard() {
        GameConfig centred = new GameConfig();
        centred.randomPaddleStart = false;
        centred.randomServeAngle = false;
        centred.brickChance = 1;
        BrickBreakerEngine game = new BrickBreakerEngine(centred);
        double[] in = new double[InputSet.HITS_AND_COLUMNS.size(centred)];
        InputSet.HITS_AND_COLUMNS.fill(game, in);
        assertEquals(0, in[6], 1e-9, "no paddle hits yet");
        for (int col = 0; col < centred.brickColumns; col++) {
            assertEquals(0.0, in[7 + col], 1e-9, "every column full, nothing cleared");
        }

        // Follow the ball until it has hit the paddle a few times with no brick broken since.
        for (int i = 0; i < 200_000 && game.paddleHitsSinceBrick() < 3 && !game.isOver(); i++) {
            double gap = game.ball().x - game.paddle().x;
            game.step(gap < -2 ? Action.LEFT : gap > 2 ? Action.RIGHT : Action.NONE);
        }
        InputSet.HITS_AND_COLUMNS.fill(game, in);
        assertEquals(Math.min(game.paddleHitsSinceBrick(), 10) / 10.0, in[6], 1e-9);
        boolean somethingCleared = false;
        for (int col = 0; col < centred.brickColumns; col++) {
            double cleared = 1.0 - game.bricksLeftInColumn(col) / (double) centred.brickRows;
            assertEquals(cleared, in[7 + col], 1e-9, "column " + col);
            somethingCleared |= cleared > 0;
        }
        assertTrue(somethingCleared, "the ball broke some bricks");
    }

    @Test
    void trainerWorksWithExtraInputs() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 20;
        ga.generations = 2;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 3;
        ga.saveBestTo = null;
        ga.inputSet = InputSet.HITS_AND_COLUMNS;
        TrainingResult r = new GeneticTrainer(ga, config).train(stats -> { });
        NeuralController c = new NeuralController(GeneticTrainer.toNetwork(r.champion(), ga, config));
        Evaluation e = new FitnessEvaluator(new BrickBreakerEngine()).play(c, 1);
        assertTrue(e.steps() > 0);
        assertEquals(17, c.network().getInputsCount());
    }

    @Test
    void mixedScoreAddsDrillBonus() {
        Evaluation game = new Evaluation(Evaluation.fitness(10, 5), 10, 5, 1, 100, Evaluation.StopReason.NO_PROGRESS);
        Score score = Score.mixed(List.of(game), 15, 20, 3000);
        assertEquals(1050 + 3000 * 0.75, score.fitness(), 1e-9);
        assertEquals(10, score.bricksHit(), 1e-9, "brick counts come from games only");
    }

    @Test
    void trainerMixesDrillsIntoGameGenerations() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 20;
        ga.generations = 3;
        ga.drillGenerations = 1;
        ga.drillsPerNetwork = 5;
        ga.gamesPerNetwork = 1;
        ga.mixedDrillsPerNetwork = 5;
        ga.validationGames = 3;
        ga.saveBestTo = null;
        ga.inputSet = InputSet.BRICK_COLUMNS;
        TrainingResult r = new GeneticTrainer(ga, config).train(stats -> { });
        GenerationStats gameGen = r.history().get(2);
        // In a mixed generation the fitness includes the drill bonus on top of the game score.
        Score best = gameGen.best();
        double gameOnly = best.games().stream().mapToInt(Evaluation::fitness).average().orElse(0);
        assertTrue(best.fitness() >= gameOnly);
        assertEquals(1, best.games().size(), "drills are not counted as games");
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
    void aimDrillLeavesFewColumnsAndIsRepeatable() {
        BrickBreakerEngine engine = new BrickBreakerEngine();
        AimDrill drill = new AimDrill(engine);
        Controller standStill = game -> Action.NONE;
        for (long seed = 0; seed < 20; seed++) {
            final AimDrill.Outcome first = drill.run(standStill, seed);
            assertTrue(engine.bricksRemaining() <= 3 * engine.config().brickRows);
            int columnsWithBricks = 0;
            for (int col = 0; col < engine.config().brickColumns; col++) {
                if (engine.bricksLeftInColumn(col) > 0) {
                    columnsWithBricks++;
                }
            }
            assertTrue(columnsWithBricks <= 3);
            assertEquals(first, drill.run(standStill, seed), "same seed, same drill");
        }
    }

    @Test
    void aimDrillRewardsHittingBrick() {
        AimDrill drill = new AimDrill(new BrickBreakerEngine());
        Controller standStill = game -> Action.NONE;
        int hit = 0;
        int missed = 0;
        for (long seed = 0; seed < 200; seed++) {
            Evaluation e = drill.evaluate(standStill, seed);
            switch (drill.run(standStill, seed)) {
                case HIT_BRICK -> {
                    hit++;
                    assertEquals(400, e.fitness());
                }
                case MISSED -> {
                    missed++;
                    assertEquals(0, e.fitness());
                }
                default -> assertEquals(100, e.fitness());
            }
        }
        assertTrue(missed > hit, "standing still mostly misses");
    }

    @Test
    void trainerRunsAimDrillStage() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 20;
        ga.generations = 3;
        ga.drillGenerations = 1;
        ga.aimDrillGenerations = 1;
        ga.drillsPerNetwork = 5;
        ga.aimDrillsPerNetwork = 5;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 3;
        ga.saveBestTo = null;
        ga.inputSet = InputSet.BRICK_COLUMNS;
        TrainingResult r = new GeneticTrainer(ga, config).train(stats -> { });
        assertEquals(3, r.history().size());
        assertEquals(5, r.history().get(1).best().games().size(), "aim drill generation scored on 5 drills");
    }

    @Test
    void findsWeightsFromExtraInputs() {
        org.neuroph.core.NeuralNetwork<?> net = NetworkFactory.create(8, InputSet.BRICK_COLUMNS, config);
        int[] extra = NetworkFactory.weightsFromInputs(net, NetworkFactory.INPUTS);
        assertEquals(8 * config.brickColumns, extra.length, "each hidden neuron has one weight per column input");

        // Zeroing exactly those weights must make the network ignore the column inputs.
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
        double[] in = new double[InputSet.BRICK_COLUMNS.size(config)];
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
        ga.inputSet = InputSet.BRICK_COLUMNS;
        TrainingResult r = new GeneticTrainer(ga, config).train(stats -> { });
        int[] extra = NetworkFactory.weightsFromInputs(NetworkFactory.create(8, InputSet.BRICK_COLUMNS, config),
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
