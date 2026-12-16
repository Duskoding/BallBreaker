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

    /** A new network for this input set, labelled with the set's name (see {@link InputSet#forNetwork}). */
    public static NeuralNetwork<?> create(int hiddenNeurons, InputSet inputs, GameConfig config) {
        NeuralNetwork<?> network = create(hiddenNeurons, inputs.size(config));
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

    /**
     * Move a trained network onto a different input set, matching inputs by name
     * ({@link InputSet#labels}). An old input that never changes (paddle y) is folded into the
     * bias, so dropping it changes nothing; a new input starts with weight 0. The result plays
     * exactly like {@code trained} until the new inputs' weights evolve. Other old inputs must
     * exist in the new set.
     */
    public static NeuralNetwork<?> convertInputs(NeuralNetwork<?> trained, InputSet to, GameConfig config) {
        InputSet from = InputSet.forNetwork(trained, config);
        List<String> oldNames = Arrays.asList(from.labels(config));
        List<String> newNames = Arrays.asList(to.labels(config));
        int hidden = trained.getLayerAt(1).getNeuronsCount() - 1;
        NeuralNetwork<?> result = create(hidden, to, config);
        Neuron[] oldInputs = trained.getLayerAt(0).getNeurons();
        Neuron[] newInputs = result.getLayerAt(0).getNeurons();
        Neuron[] oldHidden = trained.getLayerAt(1).getNeurons();
        Neuron[] newHidden = result.getLayerAt(1).getNeurons();
        double paddleY = config.paddleY() / config.height;
        for (int n = 0; n < oldHidden.length; n++) {
            if (oldHidden[n] instanceof BiasNeuron) {
                continue;
            }
            double bias = 0;
            for (Connection c : oldHidden[n].getInputConnections()) {
                Neuron source = c.getFromNeuron();
                double w = c.getWeight().getValue();
                if (source instanceof BiasNeuron) {
                    bias += w;
                    continue;
                }
                String name = oldNames.get(indexWithoutBias(oldInputs, source));
                int target = newNames.indexOf(name);
                if (target >= 0) {
                    newHidden[n].getConnectionFrom(plainAt(newInputs, target)).getWeight().setValue(w);
                } else if (name.equals("paddle y")) {
                    bias += w * paddleY;
                } else {
                    throw new IllegalArgumentException("the new input set has no \"" + name + "\"");
                }
            }
            for (Connection c : newHidden[n].getInputConnections()) {
                Neuron source = c.getFromNeuron();
                if (source instanceof BiasNeuron) {
                    c.getWeight().setValue(bias);
                } else if (!oldNames.contains(newNames.get(indexWithoutBias(newInputs, source)))) {
                    c.getWeight().setValue(0);
                }
            }
        }
        // Hidden to output weights are unchanged.
        Neuron[] oldOut = trained.getLayerAt(2).getNeurons();
        Neuron[] newOut = result.getLayerAt(2).getNeurons();
        for (int o = 0; o < oldOut.length; o++) {
            Connection[] oldC = oldOut[o].getInputConnections();
            Connection[] newC = newOut[o].getInputConnections();
            for (int k = 0; k < oldC.length; k++) {
                newC[k].getWeight().setValue(oldC[k].getWeight().getValue());
            }
        }
        return result;
    }

    private static int indexWithoutBias(Neuron[] layer, Neuron neuron) {
        int index = 0;
        for (Neuron n : layer) {
            if (n == neuron) {
                return index;
            }
            if (!(n instanceof BiasNeuron)) {
                index++;
            }
        }
        throw new IllegalArgumentException("neuron not in layer");
    }

    private static Neuron plainAt(Neuron[] layer, int index) {
        int i = 0;
        for (Neuron n : layer) {
            if (!(n instanceof BiasNeuron)) {
                if (i == index) {
                    return n;
                }
                i++;
            }
        }
        throw new IllegalArgumentException("no input " + index);
    }

    /**
     * Merge two trained networks into one with both hidden layers side by side ({@code a}'s
     * hidden neurons, then {@code b}'s) and input set {@code to}. Each parent's inputs are matched
     * by name; an input it doesn't have gets weight 0 (and a constant input it has that
     * {@code to} lacks, paddle y, folds into the bias). The outputs add the parents' output sums,
     * scaled by {@code weightA} and {@code weightB}: 1 and 0 plays exactly like {@code a}, 0 and 1
     * exactly like {@code b}, and in between is a blend for evolution to refine.
     */
    public static NeuralNetwork<?> merge(NeuralNetwork<?> a, NeuralNetwork<?> b, InputSet to, GameConfig config,
                                         double weightA, double weightB) {
        NeuralNetwork<?> na = convertInputs(a, to, config);
        NeuralNetwork<?> nb = convertInputs(b, to, config);
        int hiddenA = na.getLayerAt(1).getNeuronsCount() - 1;
        int hiddenB = nb.getLayerAt(1).getNeuronsCount() - 1;
        NeuralNetwork<?> result = create(hiddenA + hiddenB, to, config);
        Neuron[] hidden = result.getLayerAt(1).getNeurons();
        Neuron[] outputs = result.getLayerAt(2).getNeurons();
        // Hidden layer: copy each parent's incoming weights (same inputs, same order).
        int next = 0;
        for (NeuralNetwork<?> parent : List.of(na, nb)) {
            for (Neuron source : parent.getLayerAt(1).getNeurons()) {
                if (source instanceof BiasNeuron) {
                    continue;
                }
                Neuron target = hidden[next++];
                Connection[] from = source.getInputConnections();
                Connection[] into = target.getInputConnections();
                for (int k = 0; k < from.length; k++) {
                    into[k].getWeight().setValue(from[k].getWeight().getValue());
                }
            }
        }
        // Output layer: each parent's weights from its own hidden neurons, scaled; biases blended.
        Neuron bias = null;
        for (Neuron n : hidden) {
            if (n instanceof BiasNeuron) {
                bias = n;
            }
        }
        for (int o = 0; o < outputs.length; o++) {
            double biasWeight = 0;
            int offset = 0;
            for (int p = 0; p < 2; p++) {
                NeuralNetwork<?> parent = p == 0 ? na : nb;
                double scale = p == 0 ? weightA : weightB;
                int plain = 0;
                for (Connection c : parent.getLayerAt(2).getNeurons()[o].getInputConnections()) {
                    double w = c.getWeight().getValue() * scale;
                    if (c.getFromNeuron() instanceof BiasNeuron) {
                        biasWeight += w;
                    } else {
                        outputs[o].getConnectionFrom(plainAt(hidden, offset + plain)).getWeight().setValue(w);
                        plain++;
                    }
                }
                offset += plain;
            }
            outputs[o].getConnectionFrom(bias).getWeight().setValue(biasWeight);
        }
        return result;
    }
}
