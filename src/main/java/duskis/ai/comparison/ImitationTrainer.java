package duskis.ai.comparison;

import duskis.ai.InputSet;
import duskis.ai.NetworkFactory;
import duskis.ai.NeuralController;
import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.engine.GameStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.neuroph.core.NeuralNetwork;

/**
 * Teach a network to aim by copying {@link AimOracle}, instead of by evolution alone.
 *
 * <p>Round 0: the oracle plays and the network learns its moves. Each later round the network
 * plays (with an occasional oracle move so the game goes on), the oracle says what it would have
 * done in each of those positions, and the network learns from everything collected so far. So the
 * network also learns to recover from its own mistakes, which copying alone never shows it
 * (this is the DAgger method). The learning rate shrinks each round, and the round that scores
 * best on test games is kept.
 *
 * <p>Usage: {@code ./gradlew imitate --args="rounds=10 hidden=24 out=imitated.nnet"}.
 * Keys: inputs (an {@link InputSet}, default TARGET_LANDING), hidden, rounds, epochs, games
 * (per round), lr, decay, testGames, seed, out.
 */
public final class ImitationTrainer {
    /** Settings, with the values that worked best. */
    public static final class Settings {
        public InputSet inputs = InputSet.TARGET_LANDING;
        public int hidden = 24;
        public int rounds = 10;
        public int epochs = 20;
        public int gamesPerRound = 150;
        /** Learning rate in round 0; each round uses 0.8 times the one before. */
        public double learningRate = 0.01;
        public double learningRateDecay = 0.8;
        /** Share of positions kept as training examples (neighbouring steps are near copies). */
        public double sampleRate = 0.25;
        /** Chance, in rounds after 0, that the oracle's move is played instead of the network's. */
        public double oracleMoveRate = 0.1;
        public int testGames = 300;
        public long seed = 1;
        public String out = "imitated.nnet";
    }

    /** One test of a network: averages over games with target bricks. */
    public record Test(double score, double targetShare, double shotAccuracy, double winRate, double misses) {
        @Override
        public String toString() {
            return String.format("score %5.0f | targets %4.1f%% of bricks | shots on target %4.1f%% | "
                    + "wins %3.0f%% | misses %.2f", score, 100 * targetShare, 100 * shotAccuracy,
                    100 * winRate, misses);
        }
    }

    private static final long TRAINING_SEED_BASE = 900_000_000L;
    private static final long TEST_SEED_BASE = 5_000_000L;
    private static final int MAX_STEPS = 30_000;

    private ImitationTrainer() {
    }

    /** Train, print each round, and save the best round to {@code settings.out}. */
    public static NeuralNetwork<?> train(Settings s, GameConfig config) {
        NeuralNetwork<?> network = NetworkFactory.create(s.hidden, s.inputs, config);
        Backprop backprop = new Backprop(network);
        AimOracle oracle = new AimOracle();
        Random random = new Random(s.seed);
        List<double[]> xs = new ArrayList<>();
        List<double[]> ys = new ArrayList<>();
        double[] in = new double[s.inputs.size(config)];
        BrickBreakerEngine game = new BrickBreakerEngine(config);
        long gameSeed = TRAINING_SEED_BASE + s.seed * 1_000_000L;
        double bestScore = Double.NEGATIVE_INFINITY;
        Double[] bestWeights = null;

        for (int round = 0; round <= s.rounds; round++) {
            NeuralController student = new NeuralController(network);
            for (int g = 0; g < s.gamesPerRound; g++) {
                game.reset(gameSeed++);
                student.onNewGame();
                while (!game.isOver() && game.stepCount() < MAX_STEPS) {
                    Action wanted = oracle.decide(game);
                    if (random.nextDouble() < s.sampleRate) {
                        s.inputs.fill(game, in);
                        xs.add(in.clone());
                        ys.add(oneHot(wanted));
                    }
                    boolean oracleMoves = round == 0 || random.nextDouble() < s.oracleMoveRate;
                    game.step(oracleMoves ? wanted : student.decide(game));
                }
            }
            double rate = s.learningRate * Math.pow(s.learningRateDecay, round);
            double error = backprop.train(xs, ys, s.epochs, rate, s.seed * 1000 + round);
            Test test = test(new NeuralController(network), config, s.testGames);
            boolean best = test.score() > bestScore;
            System.out.printf("round %2d | %7d examples, error %.3f | %s%s%n", round, xs.size(), error, test,
                    best ? "  <- best" : "");
            if (best) {
                bestScore = test.score();
                bestWeights = network.getWeights();
                if (s.out != null) {
                    // Save as we go, so a long run that gets stopped still leaves its best round.
                    network.save(s.out);
                }
            }
        }
        double[] weights = new double[bestWeights.length];
        for (int i = 0; i < weights.length; i++) {
            weights[i] = bestWeights[i];
        }
        network.setWeights(weights);
        if (s.out != null) {
            network.save(s.out);
            System.out.println("Saved the best round to " + s.out);
        }
        return network;
    }

    private static double[] oneHot(Action action) {
        double[] y = {-1, -1, -1};
        y[action == Action.LEFT ? NeuralController.OUT_LEFT
                : action == Action.RIGHT ? NeuralController.OUT_RIGHT : NeuralController.OUT_STOP] = 1;
        return y;
    }

    /** Play {@code games} test games with target bricks (the same games every time). */
    public static Test test(Controller player, GameConfig config, int games) {
        return testFrom(player, config, games, TEST_SEED_BASE);
    }

    /** Like {@link #test}, on the games seeded {@code seedBase}, {@code seedBase + 1}, ... */
    public static Test testFrom(Controller player, GameConfig config, int games, long seedBase) {
        BrickBreakerEngine game = new BrickBreakerEngine(config);
        double score = 0;
        double targets = 0;
        double bricks = 0;
        double shots = 0;
        double onTarget = 0;
        double wins = 0;
        double misses = 0;
        for (int g = 0; g < games; g++) {
            game.reset(seedBase + g);
            player.onNewGame();
            while (!game.isOver() && game.stepCount() < MAX_STEPS) {
                game.step(player.decide(game));
            }
            score += game.score();
            targets += game.targetsHit();
            bricks += game.totalBricks() - game.bricksRemaining();
            shots += game.shotsTaken();
            onTarget += game.shotsOnTarget();
            wins += game.status() == GameStatus.WON ? 1 : 0;
            misses += config.startingLives - game.lives();
        }
        return new Test(score / games, targets / Math.max(1, bricks), onTarget / Math.max(1, shots),
                wins / games, misses / games);
    }

    public static void main(String[] args) {
        Settings s = new Settings();
        for (String arg : args) {
            String[] kv = arg.split("=", 2);
            switch (kv[0]) {
                case "inputs" -> s.inputs = InputSet.valueOf(kv[1]);
                case "hidden" -> s.hidden = Integer.parseInt(kv[1]);
                case "rounds" -> s.rounds = Integer.parseInt(kv[1]);
                case "epochs" -> s.epochs = Integer.parseInt(kv[1]);
                case "games" -> s.gamesPerRound = Integer.parseInt(kv[1]);
                case "lr" -> s.learningRate = Double.parseDouble(kv[1]);
                case "decay" -> s.learningRateDecay = Double.parseDouble(kv[1]);
                case "testGames" -> s.testGames = Integer.parseInt(kv[1]);
                case "seed" -> s.seed = Long.parseLong(kv[1]);
                case "out" -> s.out = kv[1];
                default -> throw new IllegalArgumentException("unknown setting: " + kv[0]);
            }
        }
        GameConfig config = new GameConfig();
        System.out.println("Hand-written aimer: " + test(new AimOracle(), config, s.testGames));
        train(s, config);
    }
}
