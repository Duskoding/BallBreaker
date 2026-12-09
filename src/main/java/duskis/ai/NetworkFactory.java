package duskis.ai;

import duskis.engine.GameConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.neuroph.core.Connection;
import org.neuroph.core.Layer;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.core.Neuron;
import org.neuroph.nnet.comp.neuron.BiasNeuron;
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
     * Copy a trained network's weights into a network with more inputs, so training can carry on
     * from it. Both must have the same hidden and output layers, and {@code bigger}'s first inputs
     * must mean the same as {@code trained}'s. Weights from the extra inputs are set to 0, so the
     * result plays exactly like {@code trained} until those weights evolve.
     *
     * @return {@code bigger}'s weights, in {@link NeuralNetwork#getWeights()} order
     */
    public static double[] transplant(NeuralNetwork<?> trained, NeuralNetwork<?> bigger) {
        if (trained.getLayersCount() != bigger.getLayersCount()) {
            throw new IllegalArgumentException("networks have different numbers of layers");
        }
        List<Double> weights = new ArrayList<>();
        for (int l = 0; l < bigger.getLayersCount(); l++) {
            Neuron[] newLayer = bigger.getLayerAt(l).getNeurons();
            Neuron[] oldLayer = trained.getLayerAt(l).getNeurons();
            if (l > 0 && newLayer.length != oldLayer.length) {
                throw new IllegalArgumentException("layer " + l + " has a different size");
            }
            for (int n = 0; n < newLayer.length; n++) {
                for (Connection c : newLayer[n].getInputConnections()) {
                    Neuron oldFrom = matchingNeuron(c.getFromNeuron(), bigger.getLayerAt(l - 1).getNeurons(),
                            trained.getLayerAt(l - 1).getNeurons());
                    Connection old = oldFrom == null ? null : oldLayer[n].getConnectionFrom(oldFrom);
                    weights.add(old == null ? 0.0 : old.getWeight().getValue());
                }
            }
        }
        return weights.stream().mapToDouble(Double::doubleValue).toArray();
    }

    /**
     * The neuron in {@code oldLayer} that plays the same part as {@code neuron} in {@code newLayer}:
     * the bias matches the bias, other neurons match by position (ignoring the bias). Null for an
     * input the old network doesn't have.
     */
    private static Neuron matchingNeuron(Neuron neuron, Neuron[] newLayer, Neuron[] oldLayer) {
        List<Neuron> oldPlain = new ArrayList<>();
        Neuron oldBias = null;
        for (Neuron n : oldLayer) {
            if (n instanceof BiasNeuron) {
                oldBias = n;
            } else {
                oldPlain.add(n);
            }
        }
        if (neuron instanceof BiasNeuron) {
            return oldBias;
        }
        int index = 0;
        for (Neuron n : newLayer) {
            if (n == neuron) {
                return index < oldPlain.size() ? oldPlain.get(index) : null;
            }
            if (!(n instanceof BiasNeuron)) {
                index++;
            }
        }
        return null;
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
