package duskis.ai;

import duskis.engine.Action;
import duskis.engine.Ball;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.engine.Paddle;
import org.neuroph.core.NeuralNetwork;

/**
 * Plays the game with a Neuroph neural network.
 *
 * <p>Inputs (each scaled to roughly -1..1): ball x, ball y, paddle x, paddle y, ball vx, ball vy.
 * Outputs: left, right, stop. Whichever output is largest is the move.
 */
public final class NeuralController implements Controller {
    public static final int OUT_LEFT = 0;
    public static final int OUT_RIGHT = 1;
    public static final int OUT_STOP = 2;

    private final NeuralNetwork<?> network;
    private final double[] inputs = new double[NetworkFactory.INPUTS];

    public NeuralController(NeuralNetwork<?> network) {
        this.network = network;
    }

    public NeuralNetwork<?> network() {
        return network;
    }

    @Override
    public Action decide(BrickBreakerEngine game) {
        GameConfig c = game.config();
        Ball ball = game.ball();
        Paddle paddle = game.paddle();
        inputs[0] = ball.x / c.width;
        inputs[1] = ball.y / c.height;
        inputs[2] = paddle.x / c.width;
        inputs[3] = paddle.y / c.height;
        inputs[4] = ball.vx / c.ballSpeed;
        inputs[5] = ball.vy / c.ballSpeed;

        network.setInput(inputs);
        network.calculate();
        return toAction(network.getOutput());
    }

    /** Pick the move for the strongest output. Ties go to the earlier output. */
    public static Action toAction(double[] outputs) {
        int best = 0;
        for (int i = 1; i < outputs.length; i++) {
            if (outputs[i] > outputs[best]) {
                best = i;
            }
        }
        switch (best) {
            case OUT_LEFT:
                return Action.LEFT;
            case OUT_RIGHT:
                return Action.RIGHT;
            default:
                return Action.NONE;
        }
    }
}
