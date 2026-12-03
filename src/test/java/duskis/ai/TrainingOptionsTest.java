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
        // Running into the left wall and staying there drops every ball that isn't served there.
        Controller runLeft = game -> Action.LEFT;
        Evaluation e = new FitnessEvaluator(new BrickBreakerEngine(), rules).play(runLeft, 3);
        assertEquals(Evaluation.StopReason.OUT_OF_LIVES, e.stopReason());
        assertEquals(3, e.livesLost());
        assertEquals(rules.fitness(e.bricksHit(), e.paddleHits(), 3), e.fitness());
    }

    @Test
    void stopLimitIsConfigurable() {
        GameConfig centred = new GameConfig();
        centred.randomPaddleStart = false;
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
        for (InputSet set : InputSet.values()) {
            assertEquals(set, InputSet.forInputCount(set.size(config), config));
        }
    }

    @Test
    void extraInputsDescribeTheBoard() {
        GameConfig centred = new GameConfig();
        centred.randomPaddleStart = false;
        BrickBreakerEngine game = new BrickBreakerEngine(centred);
        double[] in = new double[InputSet.HITS_AND_COLUMNS.size(centred)];
        InputSet.HITS_AND_COLUMNS.fill(game, in);
        assertEquals(0, in[6], 1e-9, "no paddle hits yet");
        for (int col = 0; col < centred.brickColumns; col++) {
            assertEquals(1.0, in[7 + col], 1e-9, "every column full");
        }

        // Stand still until the ball has hit the paddle a few times with no brick left above it.
        while (game.paddleHitsSinceBrick() < 3) {
            game.step(Action.NONE);
        }
        InputSet.HITS_AND_COLUMNS.fill(game, in);
        assertEquals(0.3, in[6], 1e-9);
        assertEquals(0.0, in[7 + 4], 1e-9, "middle-left column cleared");
        assertEquals(0.0, in[7 + 5], 1e-9, "middle-right column cleared");
        assertEquals(1.0, in[7], 1e-9, "edge column untouched");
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
}
