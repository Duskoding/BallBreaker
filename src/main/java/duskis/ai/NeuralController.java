package duskis.ai;

import duskis.engine.Action;
import duskis.engine.Ball;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import org.neuroph.core.NeuralNetwork;

/**
 * Plays the game with a Neuroph neural network.
 *
 * <p>Inputs: see {@link InputSet}. The original set is ball x, ball y, paddle x, paddle y,
 * ball vx, ball vy (each scaled to roughly -1..1). The input set is worked out from how many
 * inputs the network has. Outputs: left, right, stop. Whichever output is largest is the move.
 */
public final class NeuralController implements Controller {
    public static final int OUT_LEFT = 0;
    public static final int OUT_RIGHT = 1;
    public static final int OUT_STOP = 2;

    private final NeuralNetwork<?> network;
    private InputSet inputSet;
    private double[] inputs;
    /** 0 = the real "landing x" input, 1 = the ball's current x in its place, in between = a mix. */
    private double landingBlend;
    /** What the landing input fades into: the ball's x, or a straight-line guess (no wall bounces). */
    private boolean fadeToStraightLine;

    public NeuralController(NeuralNetwork<?> network) {
        this.network = network;
    }

    public NeuralNetwork<?> network() {
        return network;
    }

    /**
     * When true, the "landing x" input (if the network has one) gets the ball's current x instead
     * of the engine's prediction, so the network has to manage without that hint.
     */
    public void setHideLanding(boolean hide) {
        this.landingBlend = hide ? 1 : 0;
    }

    /**
     * Fade the "landing x" input out: 0 gives the engine's prediction, 1 the ball's current x
     * (as {@link #setHideLanding}), and values in between a weighted mix of the two.
     */
    public void setLandingBlend(double blend) {
        this.landingBlend = Math.max(0, Math.min(1, blend));
    }

    /**
     * Fade the landing input into {@link #straightLineX} instead of the ball's x. That is a light
     * hint (one line of arithmetic, no wall bounces); working out the bounces is left to the network.
     */
    public void setFadeToStraightLine(boolean straightLine) {
        this.fadeToStraightLine = straightLine;
    }

    /**
     * Where the ball would reach the paddle's height if it flew in a straight line, ignoring the
     * walls (so it can be off the court), as a share of the court's width. While the ball is going
     * up it's where it would come down after the top wall, again with no side walls.
     */
    public static double straightLineX(BrickBreakerEngine game) {
        Ball ball = game.ball();
        GameConfig c = game.config();
        double landingY = game.paddle().y - ball.radius;
        double down = ball.vy > 0 ? landingY - ball.y : (ball.y - ball.radius) + (landingY - ball.radius);
        double time = ball.vy == 0 ? 0 : Math.max(0, down) / Math.abs(ball.vy);
        double x = (ball.x + ball.vx * time) / c.width;
        return Math.max(-1, Math.min(2, x));
    }

    @Override
    public Action decide(BrickBreakerEngine game) {
        if (inputs == null) {
            inputs = new double[network.getInputsCount()];
            inputSet = InputSet.forNetwork(network, game.config());
        }
        inputSet.fill(game, inputs);
        if (landingBlend > 0) {
            int i = inputSet.landingIndex(game.config());
            if (i >= 0) {
                double stand = fadeToStraightLine ? straightLineX(game) : game.ball().x / game.config().width;
                inputs[i] = (1 - landingBlend) * inputs[i] + landingBlend * stand;
            }
        }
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
