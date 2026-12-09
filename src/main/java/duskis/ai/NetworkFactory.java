package duskis.ai;

import duskis.engine.GameConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.neuroph.core.Connection;
import org.neuroph.core.Layer;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.core.Neuron;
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

    /**
     * Positions in the genome (the order of {@link NeuralNetwork#getWeights()}) of the weights
     * that come straight from input number {@code firstInput} or later. Used to start those
     * weights at zero, so extra inputs are ignored until evolution finds a use for them.
     */
    public static int[] weightsFromInputs(NeuralNetwork<?> network, int firstInput) {
        List<Neuron> fromInputs = new ArrayList<>();
        Neuron[] inputs = network.getInputNeurons();
        fromInputs.addAll(Arrays.asList(inputs).subList(firstInput, inputs.length));
        List<Integer> positions = new ArrayList<>();
        int index = 0;
        // Same order as NeuralNetwork.getWeights(): layer by layer, neuron by neuron, input connections.
        for (Layer layer : network.getLayers()) {
            for (Neuron neuron : layer.getNeurons()) {
                for (Connection connection : neuron.getInputConnections()) {
                    if (fromInputs.contains(connection.getFromNeuron())) {
                        positions.add(index);
                    }
                    index++;
                }
            }
        }
        return positions.stream().mapToInt(Integer::intValue).toArray();
    }
}
