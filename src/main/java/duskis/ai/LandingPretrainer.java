package duskis.ai;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import duskis.sim.TrackingBot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import org.neuroph.core.Connection;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.core.Neuron;
import org.neuroph.nnet.MultiLayerPerceptron;
import org.neuroph.util.TransferFunctionType;

/**
 * Teaches a network's hidden layer to work out where the ball will land, from raw inputs only,
 * and hands that hidden layer to a game-playing network.
 *
 * <ol>
 *   <li>A practice network (same inputs and hidden layer, one output) learns by backpropagation to
 *       guess the landing x. The engine's prediction is used only to mark its guesses, never as an
 *       input.</li>
 *   <li>Its input-to-hidden weights are copied into a normal 3-output player network; the
 *       hidden-to-output weights start small and random.</li>
 *   <li>That network is then trained by the genetic algorithm on game score only
 *       ({@code ./gradlew train --args="from=<out> ..."}).</li>
 * </ol>
 * The final player never sees the landing point: it has to compute it in its own neurons.
 *
 * <p>Usage: {@code ./gradlew run -PmainClass=duskis.ai.LandingPretrainer --args="hidden=24 out=pre.nnet"}.
 * Keys: inputs, hidden, games, epochs, lr, seed, out.
 */
public final class LandingPretrainer {
    private LandingPretrainer() {
    }

    public static void main(String[] args) {
        InputSet inputs = InputSet.TARGET;
        int hidden = 24;
        int games = 400;
        int epochs = 40;
        double lr = 0.01;
        long seed = 1;
        String out = "pretrained.nnet";
        for (String arg : args) {
            String[] kv = arg.split("=", 2);
            switch (kv[0]) {
                case "inputs" -> inputs = InputSet.valueOf(kv[1]);
                case "hidden" -> hidden = Integer.parseInt(kv[1]);
                case "games" -> games = Integer.parseInt(kv[1]);
                case "epochs" -> epochs = Integer.parseInt(kv[1]);
                case "lr" -> lr = Double.parseDouble(kv[1]);
                case "seed" -> seed = Long.parseLong(kv[1]);
                case "out" -> out = kv[1];
                default -> throw new IllegalArgumentException("unknown key: " + kv[0]);
            }
        }
        GameConfig config = new GameConfig();
        NeuralNetwork<?> player = pretrain(inputs, hidden, games, epochs, lr, seed, config, true);
        player.save(out);
        System.out.println("Saved " + out);
    }

    /** Run steps 1 and 2 and return the player network (ready for genetic training). */
    public static NeuralNetwork<?> pretrain(InputSet inputs, int hidden, int games, int epochs, double lr,
                                            long seed, GameConfig config, boolean verbose) {
        int n = inputs.size(config);
        NeuralNetwork<?> practice = new MultiLayerPerceptron(TransferFunctionType.TANH, n, hidden, 1);
        Random random = new Random(seed);
        // Small starting weights: Neuroph's default range saturates tanh, and nothing can be learned.
        double[] start = new double[practice.getWeights().length];
        for (int i = 0; i < start.length; i++) {
            start[i] = (random.nextDouble() * 2 - 1) * 0.3;
        }
        practice.setWeights(start);

        List<double[]> xs = new ArrayList<>();
        List<double[]> ys = new ArrayList<>();
        collect(inputs, games, seed, config, xs, ys);
        int split = xs.size() * 9 / 10;
        Backprop backprop = new Backprop(practice);
        double rate = lr;
        for (int round = 0; round < 5; round++) {
            backprop.train(xs.subList(0, split), ys.subList(0, split), epochs / 5, rate, seed * 100 + round);
            rate *= 0.6;
            if (verbose) {
                System.out.printf(Locale.ROOT, "round %d: landing guess off by %.1f px on average (held-out)%n",
                        round + 1, meanError(practice, xs.subList(split, xs.size()), ys.subList(split, ys.size()),
                                config));
            }
        }

        NeuralNetwork<?> player = NetworkFactory.create(hidden, inputs, config);
        copyHiddenLayer(practice, player, random);
        return player;
    }

    /** Positions from games played by a simple bot, labelled with where the ball will land (-1..1). */
    static void collect(InputSet inputs, int games, long seed, GameConfig config, List<double[]> xs,
                        List<double[]> ys) {
        BrickBreakerEngine game = new BrickBreakerEngine(config);
        TrackingBot bot = new TrackingBot(seed);
        Random sample = new Random(seed + 7);
        for (int g = 0; g < games; g++) {
            game.reset(seed * 1_000_000 + g);
            bot.onNewGame();
            for (int step = 0; step < 6000 && !game.isOver(); step++) {
                if (sample.nextDouble() < 0.1) {
                    double[] x = new double[inputs.size(config)];
                    inputs.fill(game, x);
                    xs.add(x);
                    ys.add(new double[] {game.predictLandingX() / config.width * 2 - 1});
                }
                game.step(bot.decide(game));
            }
        }
    }

    /** Average distance (pixels) between the practice network's guess and the real landing x. */
    static double meanError(NeuralNetwork<?> practice, List<double[]> xs, List<double[]> ys, GameConfig config) {
        double sum = 0;
        for (int i = 0; i < xs.size(); i++) {
            practice.setInput(xs.get(i));
            practice.calculate();
            sum += Math.abs(practice.getOutput()[0] - ys.get(i)[0]) / 2 * config.width;
        }
        return sum / Math.max(1, xs.size());
    }

    /** Copy input-to-hidden weights (same shape in both), and start hidden-to-output small and random. */
    static void copyHiddenLayer(NeuralNetwork<?> from, NeuralNetwork<?> to, Random random) {
        Neuron[] fromHidden = from.getLayerAt(1).getNeurons();
        Neuron[] toHidden = to.getLayerAt(1).getNeurons();
        for (int h = 0; h < toHidden.length; h++) {
            Connection[] src = fromHidden[h].getInputConnections();
            Connection[] dst = toHidden[h].getInputConnections();
            for (int k = 0; k < dst.length; k++) {
                dst[k].getWeight().setValue(src[k].getWeight().getValue());
            }
        }
        for (Neuron outNeuron : to.getLayerAt(2).getNeurons()) {
            for (Connection c : outNeuron.getInputConnections()) {
                c.getWeight().setValue((random.nextDouble() * 2 - 1) * 0.1);
            }
        }
    }
}
