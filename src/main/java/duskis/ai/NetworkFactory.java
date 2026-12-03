package duskis.ai;

import duskis.engine.GameConfig;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

/** Builds the Neuroph network shape every AI player uses. */
public final class NetworkFactory {
    /** Ball x, ball y, paddle x, paddle y, ball vx, ball vy (the {@link InputSet#BASIC} inputs). */
    public static final int INPUTS = 6;
    /** Left, right, stop. */
    public static final int OUTPUTS = 3;

    private NetworkFactory() {
    }

    public static NeuralNetwork<?> create(int hiddenNeurons) {
        return create(hiddenNeurons, INPUTS);
    }

    public static NeuralNetwork<?> create(int hiddenNeurons, InputSet inputs, GameConfig config) {
        return create(hiddenNeurons, inputs.size(config));
    }

    private static NeuralNetwork<?> create(int hiddenNeurons, int inputs) {
        return new MultiLayerPerceptron(TransferFunctionType.TANH, inputs, hiddenNeurons, OUTPUTS);
    }

    /** Number of weights (genes) a network with this many hidden neurons has. */
    public static int weightCount(int hiddenNeurons) {
        return create(hiddenNeurons).getWeights().length;
    }

    public static int weightCount(int hiddenNeurons, InputSet inputs, GameConfig config) {
        return create(hiddenNeurons, inputs, config).getWeights().length;
    }
}
