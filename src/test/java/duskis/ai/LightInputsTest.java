package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import duskis.engine.Action;
import duskis.engine.Ball;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.neuroph.core.NeuralNetwork;

class LightInputsTest {
    private final GameConfig config = new GameConfig();

    @Test
    void networksRememberTheirInputSet() {
        // RAW_TARGET and TARGET both have 8 inputs: the label tells them apart.
        NeuralNetwork<?> raw = NetworkFactory.create(6, InputSet.RAW_TARGET, config);
        assertEquals(InputSet.TARGET.size(config), raw.getInputsCount());
        assertEquals(InputSet.RAW_TARGET, InputSet.forNetwork(raw, config));
        NeuralNetwork<?> line = NetworkFactory.create(6, InputSet.TARGET_LINE, config);
        assertEquals(InputSet.TARGET_LINE, InputSet.forNetwork(line, config));
        // An unlabelled network falls back to the first set with its input count.
        line.setLabel(null);
        assertEquals(InputSet.TARGET_LANDING, InputSet.forNetwork(line, config));
    }

    @Test
    void straightLineGuessMatchesTheLandingWhenNoWallIsInTheWay() {
        BrickBreakerEngine game = new BrickBreakerEngine(config);
        game.reset(3);
        Ball ball = game.ball();
        ball.x = config.width / 2;
        ball.y = config.height / 2;
        ball.vx = 30;
        ball.vy = 400;
        assertEquals(game.predictLandingX() / config.width, NeuralController.straightLineX(game), 1e-9);
        double[] in = new double[InputSet.TARGET_LINE.size(config)];
        InputSet.TARGET_LINE.fill(game, in);
        assertEquals(NeuralController.straightLineX(game), in[InputSet.TARGET_LINE.landingIndex(config)], 0);
    }

    @Test
    void straightLineGuessIgnoresTheWalls() {
        BrickBreakerEngine game = new BrickBreakerEngine(config);
        game.reset(3);
        Ball ball = game.ball();
        ball.x = config.width - 50;
        ball.y = config.height / 2;
        ball.vx = 400;
        ball.vy = 400;
        // Heading off the right side: the guess is past the wall, the real landing bounced back.
        assertEquals(true, NeuralController.straightLineX(game) > 1);
        assertEquals(true, game.predictLandingX() < config.width);
    }

    @Test
    void rawInputsAreGameState() {
        BrickBreakerEngine game = new BrickBreakerEngine(config);
        game.reset(5);
        double[] in = new double[InputSet.RAW_TARGET.size(config)];
        InputSet.RAW_TARGET.fill(game, in);
        assertEquals(game.ball().x / config.width, in[0], 0);
        assertEquals(game.paddle().x / config.width, in[4], 0);
        assertEquals(0, in[5], 0, "paddle at rest");
        assertEquals(8, InputSet.RAW_TARGET.labels(config).length);
    }

    @Test
    void earlyPaddleAccelerationIsRestoredAfterTraining() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 6;
        ga.generations = 2;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 1;
        ga.threads = 1;
        ga.saveBestTo = null;
        ga.earlyAccelGenerations = 1;
        ga.earlyAccel = 0;
        GameConfig game = new GameConfig();
        new GeneticTrainer(ga, game).train(stats -> { });
        assertEquals(new GameConfig().paddleAcceleration, game.paddleAcceleration, 0);
    }

    @Test
    void convertingToRawInputsKeepsThePlay() {
        // A TARGET_LINE network moved onto RAW_LINE: paddle y folds into the bias, paddle speed starts at 0.
        NeuralNetwork<?> line = NetworkFactory.create(6, InputSet.TARGET_LINE, config);
        Random random = new Random(9);
        double[] w = new double[line.getWeights().length];
        for (int i = 0; i < w.length; i++) {
            w[i] = random.nextDouble() * 2 - 1;
        }
        line.setWeights(w);
        NeuralNetwork<?> raw = NetworkFactory.convertInputs(line, InputSet.RAW_LINE, config);
        assertEquals(InputSet.RAW_LINE, InputSet.forNetwork(raw, config));
        BrickBreakerEngine a = new BrickBreakerEngine(config);
        BrickBreakerEngine b = new BrickBreakerEngine(config);
        a.reset(8);
        b.reset(8);
        NeuralController before = new NeuralController(line);
        NeuralController after = new NeuralController(raw);
        for (int i = 0; i < 3000 && !a.isOver(); i++) {
            Action move = before.decide(a);
            double[] out1 = line.getOutput().clone();
            assertEquals(move, after.decide(b), "step " + i);
            double[] out2 = raw.getOutput();
            for (int k = 0; k < out1.length; k++) {
                assertEquals(out1[k], out2[k], 1e-9, "step " + i);
            }
            a.step(move);
            b.step(move);
        }
    }
}
