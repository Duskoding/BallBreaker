package duskis.ai;

import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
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
    private boolean hideLanding;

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
        this.hideLanding = hide;
    }

    @Override
    public Action decide(BrickBreakerEngine game) {
        if (inputs == null) {
            inputs = new double[network.getInputsCount()];
            inputSet = InputSet.forInputCount(inputs.length, game.config());
        }
        inputSet.fill(game, inputs);
        if (hideLanding) {
            int i = inputSet.landingIndex(game.config());
            if (i >= 0) {
                inputs[i] = game.ball().x / game.config().width;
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
