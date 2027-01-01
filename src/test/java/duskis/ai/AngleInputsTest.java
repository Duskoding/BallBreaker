package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import duskis.engine.Paddle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.neuroph.core.NeuralNetwork;

/** The teacher's 3 inputs: ball x, paddle x, and the angle from the paddle to the target brick. */
class AngleInputsTest {
    private final GameConfig config = new GameConfig();

    @Test
    void threeInputsWithNoLandingSlot() {
        assertEquals(3, InputSet.PADDLE_TO_TARGET.size(config));
        assertEquals(-1, InputSet.PADDLE_TO_TARGET.landingIndex(config));
        assertArrayEquals(new String[] {"ball x", "paddle x", "target angle"},
                InputSet.PADDLE_TO_TARGET.labels(config));
    }

    @Test
    void ballAndPaddleAreScaledToTheScreenWidth() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        double[] in = new double[3];
        InputSet.PADDLE_TO_TARGET.fill(game, in);
        assertEquals(game.ball().x / config.width, in[0], 1e-9);
        assertEquals(game.paddle().x / config.width, in[1], 1e-9);
    }

    @Test
    void teachersAngleFromPaddleToTarget() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        double[] in = new double[3];
        Paddle p = game.paddle();
        double targetX = game.target().x + game.target().width / 2;
        p.x = targetX;
        InputSet.PADDLE_TO_TARGET.fill(game, in);
        assertEquals(0, in[2], 1e-9, "target straight above the paddle");
        p.x = targetX - 100;
        InputSet.PADDLE_TO_TARGET.fill(game, in);
        assertTrue(in[2] > 0, "target up and to the right");
        p.x = targetX + 100;
        InputSet.PADDLE_TO_TARGET.fill(game, in);
        assertTrue(in[2] < 0, "target up and to the left");
    }

    @Test
    void smallNetworksTrain() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 10;
        ga.generations = 2;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 2;
        ga.saveBestTo = null;
        ga.inputSet = InputSet.PADDLE_TO_TARGET;
        TrainingResult r = new GeneticTrainer(ga, config).train(s -> { });
        assertEquals(NetworkFactory.weightCount(8, InputSet.PADDLE_TO_TARGET, config), r.champion().length);
    }

    @Test
    void networkRemembersItsInputSetAcrossSaveAndLoad(@TempDir java.io.File dir) {
        NeuralNetwork<?> net = NetworkFactory.create(8, InputSet.PADDLE_TO_TARGET, config);
        String file = new java.io.File(dir, "n.nnet").getPath();
        net.save(file);
        assertEquals(InputSet.PADDLE_TO_TARGET, InputSet.forNetwork(NeuralNetwork.createFromFile(file), config));
    }
}
