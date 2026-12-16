package duskis.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.Ball;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import duskis.engine.Paddle;
import org.junit.jupiter.api.Test;

class AngleInputsTest {
    private final GameConfig config = new GameConfig();

    @Test
    void sizesAndLookup() {
        assertEquals(3, InputSet.PADDLE_ANGLE.size(config));
        assertEquals(4, InputSet.PADDLE_TARGET_ANGLES.size(config));
        assertEquals(InputSet.PADDLE_ANGLE, InputSet.forInputCount(3, config));
        assertEquals(InputSet.PADDLE_TARGET_ANGLES, InputSet.forInputCount(4, config));
        assertEquals(-1, InputSet.PADDLE_TARGET_ANGLES.landingIndex(config));
    }

    @Test
    void paddleAngleIsZeroInCentreAndOneAtTheEdges() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        Paddle p = game.paddle();
        Ball ball = game.ball();
        double[] in = new double[3];

        ball.x = p.x;
        InputSet.PADDLE_ANGLE.fill(game, in);
        assertEquals(0, in[2], 1e-9);
        assertEquals(ball.x / config.width, in[0], 1e-9);
        assertEquals(p.x / config.width, in[1], 1e-9);

        // Concave paddle: the right edge sends the ball up-left (-60 degrees), the left edge up-right.
        ball.x = p.right();
        InputSet.PADDLE_ANGLE.fill(game, in);
        assertEquals(-1, in[2], 1e-9);
        ball.x = p.left();
        InputSet.PADDLE_ANGLE.fill(game, in);
        assertEquals(1, in[2], 1e-9);
    }

    @Test
    void targetAngleMatchesPaddleAngleWhenShotWouldGoAtTarget() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        double[] in = new double[4];
        // Directly below the target, the target angle is 0.
        game.ball().x = game.target().x + game.target().width / 2;
        InputSet.PADDLE_TARGET_ANGLES.fill(game, in);
        assertEquals(0, in[3], 1e-9);
        // Left of the target, the target is up-right: a positive angle, like the left edge's bounce.
        game.ball().x -= 100;
        InputSet.PADDLE_TARGET_ANGLES.fill(game, in);
        assertTrue(in[3] > 0);
    }

    @Test
    void smallNetworksTrain() {
        GaConfig ga = new GaConfig();
        ga.populationSize = 10;
        ga.generations = 2;
        ga.gamesPerNetwork = 1;
        ga.validationGames = 2;
        ga.saveBestTo = null;
        ga.inputSet = InputSet.PADDLE_TARGET_ANGLES;
        TrainingResult r = new GeneticTrainer(ga, config).train(s -> { });
        assertEquals(NetworkFactory.weightCount(8, InputSet.PADDLE_TARGET_ANGLES, config), r.champion().length);
    }

    @Test
    void ballPaddleTargetHasTheTargetAngleAsThirdInput() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        double[] four = new double[4];
        double[] three = new double[3];
        game.ball().x = game.target().x - 50;
        InputSet.PADDLE_TARGET_ANGLES.fill(game, four);
        InputSet.BALL_PADDLE_TARGET.fill(game, three);
        assertEquals(four[0], three[0], 1e-12);
        assertEquals(four[1], three[1], 1e-12);
        assertEquals(four[3], three[2], 1e-12, "third input is the target angle");
        assertEquals("target angle", InputSet.BALL_PADDLE_TARGET.labels(config)[2]);
    }

    @Test
    void networkRemembersItsInputSetAcrossSaveAndLoad(@org.junit.jupiter.api.io.TempDir java.io.File dir) {
        org.neuroph.core.NeuralNetwork<?> net = NetworkFactory.create(8, InputSet.BALL_PADDLE_TARGET, config);
        String file = new java.io.File(dir, "n.nnet").getPath();
        net.save(file);
        org.neuroph.core.NeuralNetwork<?> loaded = org.neuroph.core.NeuralNetwork.createFromFile(file);
        assertEquals(InputSet.BALL_PADDLE_TARGET, InputSet.forNetwork(loaded, config));
        // An unlabelled 3-input network still goes by count (the older PADDLE_ANGLE).
        loaded.setLabel(null);
        assertEquals(InputSet.PADDLE_ANGLE, InputSet.forNetwork(loaded, config));
    }

    @Test
    void teachersAngleFromPaddleToBall() {
        BrickBreakerEngine game = new BrickBreakerEngine();
        double[] in = new double[3];
        Paddle p = game.paddle();
        Ball ball = game.ball();
        ball.x = p.x;
        ball.y = p.y - 200;
        InputSet.PADDLE_TO_BALL.fill(game, in);
        assertEquals(0, in[2], 1e-9, "straight above");
        ball.x = p.x + 200;
        InputSet.PADDLE_TO_BALL.fill(game, in);
        assertEquals(0.5, in[2], 1e-9, "45 degrees to the right");
        ball.y = p.y - 20;
        InputSet.PADDLE_TO_BALL.fill(game, in);
        assertTrue(in[2] > 0.9, "low and to the right: nearly level");
        assertEquals("angle to ball", InputSet.PADDLE_TO_BALL.labels(config)[2]);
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
        assertEquals("paddle to target", InputSet.PADDLE_TO_TARGET.labels(config)[2]);
    }
}
