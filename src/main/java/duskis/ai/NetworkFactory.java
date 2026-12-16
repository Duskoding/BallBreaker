package duskis.ai;

import duskis.engine.GameConfig;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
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
        NeuralNetwork<?> network = create(hiddenNeurons, inputs.size(config));
        // Saved with the network, so a loaded network knows its inputs even when two sets have the
        // same number of them.
        network.setLabel(inputs.name());
        return network;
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
        return transplant(trained, bigger, null, 0);
    }

    /**
     * Like {@link #transplant(NeuralNetwork, NeuralNetwork)}, but {@code bigger} may also have more
     * hidden neurons. Weights into a new hidden neuron are random in [-range, range] (0 if
     * {@code random} is null), and weights out of it are 0, so the result still plays exactly like
     * {@code trained}; mutating its outgoing weights then lets evolution use the new neuron.
     */
    public static double[] transplant(NeuralNetwork<?> trained, NeuralNetwork<?> bigger, Random random,
                                      double range) {
        if (trained.getLayersCount() != bigger.getLayersCount()) {
            throw new IllegalArgumentException("networks have different numbers of layers");
        }
        int last = bigger.getLayersCount() - 1;
        if (bigger.getLayerAt(last).getNeuronsCount() != trained.getLayerAt(last).getNeuronsCount()) {
            throw new IllegalArgumentException("networks have different numbers of outputs");
        }
        if (bigger.getInputsCount() < trained.getInputsCount()) {
            throw new IllegalArgumentException("the new network has fewer inputs");
        }
        List<Double> weights = new ArrayList<>();
        for (int l = 1; l < bigger.getLayersCount(); l++) {
            Neuron[] newLayer = bigger.getLayerAt(l).getNeurons();
            Neuron[] oldLayer = trained.getLayerAt(l).getNeurons();
            if (newLayer.length < oldLayer.length) {
                throw new IllegalArgumentException("layer " + l + " is smaller");
            }
            for (Neuron neuron : newLayer) {
                Neuron oldNeuron = matchingNeuron(neuron, newLayer, oldLayer);
                for (Connection c : neuron.getInputConnections()) {
                    Neuron oldFrom = matchingNeuron(c.getFromNeuron(), bigger.getLayerAt(l - 1).getNeurons(),
                            trained.getLayerAt(l - 1).getNeurons());
                    Connection old = oldNeuron == null || oldFrom == null ? null
                            : oldNeuron.getConnectionFrom(oldFrom);
                    if (old != null) {
                        weights.add(old.getWeight().getValue());
                    } else if (oldNeuron == null && random != null) {
                        weights.add((random.nextDouble() * 2 - 1) * range);
                    } else {
                        weights.add(0.0);
                    }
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
        if (firstInput >= inputs.length) {
            return new int[0];
        }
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
