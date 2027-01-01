package duskis.ai.comparison;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.neuroph.core.Connection;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.core.Neuron;
import org.neuroph.nnet.comp.neuron.BiasNeuron;

/**
 * Plain stochastic gradient descent (backpropagation) for the tanh networks from
 * {@link NetworkFactory}. It reads the Neuroph network's weights, trains a copy in arrays (much
 * faster than Neuroph's own learning rules here), and writes them back into the network.
 */
public final class Backprop {
    private final Neuron[][] layers;
    private final Connection[][][] inputs;
    /** For each connection, the position of its source neuron in the previous layer. */
    private final int[][][] sources;

    public Backprop(NeuralNetwork<?> network) {
        int count = network.getLayersCount();
        layers = new Neuron[count][];
        inputs = new Connection[count][][];
        sources = new int[count][][];
        for (int l = 0; l < count; l++) {
            layers[l] = network.getLayerAt(l).getNeurons();
        }
        for (int l = 1; l < count; l++) {
            List<Neuron> previous = Arrays.asList(layers[l - 1]);
            inputs[l] = new Connection[layers[l].length][];
            sources[l] = new int[layers[l].length][];
            for (int n = 0; n < layers[l].length; n++) {
                inputs[l][n] = layers[l][n].getInputConnections();
                sources[l][n] = new int[inputs[l][n].length];
                for (int k = 0; k < inputs[l][n].length; k++) {
                    sources[l][n][k] = previous.indexOf(inputs[l][n][k].getFromNeuron());
                }
            }
        }
    }

    /**
     * Train on {@code xs -> ys} (targets in -1..1) for {@code epochs} passes in random order,
     * then store the weights in the network.
     *
     * @return the mean squared error (summed over outputs) of the last pass
     */
    public double train(List<double[]> xs, List<double[]> ys, int epochs, double learningRate, long seed) {
        double[][][] w = readWeights();
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < xs.size(); i++) {
            order.add(i);
        }
        Random random = new Random(seed);
        int last = layers.length - 1;
        double error = 0;
        for (int epoch = 0; epoch < epochs; epoch++) {
            Collections.shuffle(order, random);
            error = 0;
            for (int i : order) {
                double[][] out = forward(xs.get(i), w);
                double[][] delta = new double[layers.length][];
                delta[last] = new double[layers[last].length];
                for (int n = 0; n < delta[last].length; n++) {
                    double e = out[last][n] - ys.get(i)[n];
                    error += e * e;
                    delta[last][n] = e * (1 - out[last][n] * out[last][n]);
                }
                for (int l = last; l >= 2; l--) {
                    delta[l - 1] = new double[layers[l - 1].length];
                    for (int n = 0; n < layers[l].length; n++) {
                        for (int k = 0; k < w[l][n].length; k++) {
                            delta[l - 1][sources[l][n][k]] += delta[l][n] * w[l][n][k];
                        }
                    }
                    for (int n = 0; n < delta[l - 1].length; n++) {
                        delta[l - 1][n] *= 1 - out[l - 1][n] * out[l - 1][n];
                    }
                }
                for (int l = 1; l <= last; l++) {
                    for (int n = 0; n < layers[l].length; n++) {
                        for (int k = 0; k < w[l][n].length; k++) {
                            w[l][n][k] -= learningRate * delta[l][n] * out[l - 1][sources[l][n][k]];
                        }
                    }
                }
            }
            error /= Math.max(1, xs.size());
        }
        writeWeights(w);
        return error;
    }

    private double[][] forward(double[] x, double[][][] w) {
        double[][] out = new double[layers.length][];
        out[0] = new double[layers[0].length];
        int next = 0;
        for (int n = 0; n < layers[0].length; n++) {
            out[0][n] = layers[0][n] instanceof BiasNeuron ? 1 : x[next++];
        }
        for (int l = 1; l < layers.length; l++) {
            out[l] = new double[layers[l].length];
            for (int n = 0; n < layers[l].length; n++) {
                if (layers[l][n] instanceof BiasNeuron) {
                    out[l][n] = 1;
                    continue;
                }
                double sum = 0;
                for (int k = 0; k < w[l][n].length; k++) {
                    sum += w[l][n][k] * out[l - 1][sources[l][n][k]];
                }
                out[l][n] = Math.tanh(sum);
            }
        }
        return out;
    }

    private double[][][] readWeights() {
        double[][][] w = new double[layers.length][][];
        for (int l = 1; l < layers.length; l++) {
            w[l] = new double[layers[l].length][];
            for (int n = 0; n < layers[l].length; n++) {
                w[l][n] = new double[inputs[l][n].length];
                for (int k = 0; k < w[l][n].length; k++) {
                    w[l][n][k] = inputs[l][n][k].getWeight().getValue();
                }
            }
        }
        return w;
    }

    private void writeWeights(double[][][] w) {
        for (int l = 1; l < layers.length; l++) {
            for (int n = 0; n < layers[l].length; n++) {
                for (int k = 0; k < w[l][n].length; k++) {
                    inputs[l][n][k].getWeight().setValue(w[l][n][k]);
                }
            }
        }
    }
}
