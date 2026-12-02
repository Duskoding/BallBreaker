package duskis.ai;

import org.neuroph.core.NeuralNetwork;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

/** Builds the Neuroph network shape every AI player uses. */
public final class NetworkFactory {
    /** Ball x, ball y, paddle x, paddle y, ball vx, ball vy. */
    public static final int INPUTS = 6;
    /** Left, right, stop. */
    public static final int OUTPUTS = 3;

    private NetworkFactory() {
    }

    public static NeuralNetwork<?> create(int hiddenNeurons) {
        return new MultiLayerPerceptron(TransferFunctionType.TANH, INPUTS, hiddenNeurons, OUTPUTS);
    }

    /** Number of weights (genes) a network with this many hidden neurons has. */
    public static int weightCount(int hiddenNeurons) {
        return create(hiddenNeurons).getWeights().length;
    }
}
