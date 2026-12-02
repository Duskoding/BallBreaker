package duskis.ai;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import org.neuroph.core.NeuralNetwork;

/**
 * Trains Neuroph networks to play with a genetic algorithm. No GUI is involved.
 *
 * <p>Each network's weights are its genome. Every generation, each network plays one game and
 * gets a fitness score (see {@link FitnessEvaluator}). The next generation is made of:
 * <ul>
 *   <li>the top {@code eliteCount} networks, copied unchanged, and</li>
 *   <li>children: two parents picked by tournament selection, their weights mixed gene by gene
 *       (uniform crossover), then a few weights randomly nudged (mutation).</li>
 * </ul>
 *
 * <p>Run with {@code ./gradlew train}.
 */
public final class GeneticTrainer {
    private final GaConfig ga;
    private final GameConfig game;
    private final Random random;

    public GeneticTrainer(GaConfig ga, GameConfig game) {
        this.ga = ga;
        this.game = game;
        this.random = new Random(ga.seed);
    }

    /** Run every generation and return the stats for each. */
    public List<GenerationStats> train(Consumer<GenerationStats> onGeneration) {
        int genes = NetworkFactory.weightCount(ga.hiddenNeurons);
        double[][] population = new double[ga.populationSize][];
        for (int i = 0; i < population.length; i++) {
            population[i] = randomGenome(genes);
        }

        List<GenerationStats> history = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(ga.threads);
        // Neuroph networks and engines aren't thread-safe, so every worker thread gets its own.
        ThreadLocal<Worker> workers = ThreadLocal.withInitial(Worker::new);
        try {
            for (int gen = 1; gen <= ga.generations; gen++) {
                Evaluation[] scores = evaluateAll(population, pool, workers);
                Integer[] ranking = rank(scores);

                Evaluation best = scores[ranking[0]];
                double average = Arrays.stream(scores).mapToInt(Evaluation::fitness).average().orElse(0);
                GenerationStats stats = new GenerationStats(gen, best, average, population[ranking[0]].clone());
                history.add(stats);
                onGeneration.accept(stats);

                if (gen < ga.generations) {
                    population = nextGeneration(population, scores, ranking);
                }
            }
        } finally {
            pool.shutdown();
        }
        return history;
    }

    private Evaluation[] evaluateAll(double[][] population, ExecutorService pool, ThreadLocal<Worker> workers) {
        List<Future<Evaluation>> futures = new ArrayList<>(population.length);
        for (double[] genome : population) {
            futures.add(pool.submit(() -> workers.get().evaluate(genome)));
        }
        Evaluation[] scores = new Evaluation[population.length];
        try {
            for (int i = 0; i < scores.length; i++) {
                scores[i] = futures.get(i).get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("training interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("a network failed to play", e.getCause());
        }
        return scores;
    }

    /** Indices of the population, best fitness first. Ties keep population order (stable sort). */
    private static Integer[] rank(Evaluation[] scores) {
        Integer[] order = new Integer[scores.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingInt((Integer i) -> scores[i].fitness()).reversed());
        return order;
    }

    private double[][] nextGeneration(double[][] population, Evaluation[] scores, Integer[] ranking) {
        double[][] next = new double[population.length][];
        int elites = Math.min(ga.eliteCount, population.length);
        for (int i = 0; i < elites; i++) {
            next[i] = population[ranking[i]].clone();
        }
        for (int i = elites; i < next.length; i++) {
            double[] mum = population[tournament(scores)];
            double[] dad = population[tournament(scores)];
            next[i] = mutate(crossover(mum, dad));
        }
        return next;
    }

    private int tournament(Evaluation[] scores) {
        int best = random.nextInt(scores.length);
        for (int i = 1; i < ga.tournamentSize; i++) {
            int challenger = random.nextInt(scores.length);
            if (scores[challenger].fitness() > scores[best].fitness()) {
                best = challenger;
            }
        }
        return best;
    }

    private double[] crossover(double[] a, double[] b) {
        double[] child = new double[a.length];
        for (int i = 0; i < child.length; i++) {
            child[i] = random.nextBoolean() ? a[i] : b[i];
        }
        return child;
    }

    private double[] mutate(double[] genome) {
        for (int i = 0; i < genome.length; i++) {
            if (random.nextDouble() < ga.mutationRate) {
                genome[i] += random.nextGaussian() * ga.mutationStrength;
            }
        }
        return genome;
    }

    private double[] randomGenome(int genes) {
        double[] genome = new double[genes];
        for (int i = 0; i < genes; i++) {
            genome[i] = (random.nextDouble() * 2 - 1) * ga.initialWeightRange;
        }
        return genome;
    }

    /** Builds a Neuroph network from a genome. */
    public static NeuralNetwork<?> toNetwork(double[] genome, int hiddenNeurons) {
        NeuralNetwork<?> network = NetworkFactory.create(hiddenNeurons);
        network.setWeights(genome);
        return network;
    }

    /** One per thread: a reusable network, controller and engine. */
    private final class Worker {
        private final NeuralNetwork<?> network = NetworkFactory.create(ga.hiddenNeurons);
        private final NeuralController controller = new NeuralController(network);
        private final FitnessEvaluator evaluator = new FitnessEvaluator(new BrickBreakerEngine(game));

        Evaluation evaluate(double[] genome) {
            network.setWeights(genome);
            return evaluator.play(controller);
        }
    }

    /** {@code ./gradlew train} or {@code ./gradlew train --args="<population> <generations>"}. */
    public static void main(String[] args) {
        GaConfig ga = new GaConfig();
        if (args.length > 0) {
            ga.populationSize = Integer.parseInt(args[0]);
        }
        if (args.length > 1) {
            ga.generations = Integer.parseInt(args[1]);
        }
        System.out.printf(Locale.ROOT,
                "Training %d networks x %d generations (%d hidden neurons, %d weights, %d threads)%n",
                ga.populationSize, ga.generations, ga.hiddenNeurons,
                NetworkFactory.weightCount(ga.hiddenNeurons), ga.threads);

        long start = System.nanoTime();
        new GeneticTrainer(ga, new GameConfig()).train(stats -> {
            Evaluation b = stats.best();
            System.out.printf(Locale.ROOT,
                    "gen %2d | best %5d (bricks %2d, paddle hits %3d, %s) | avg %7.1f | %5.1f s%n",
                    stats.generation(), b.fitness(), b.bricksHit(), b.paddleHits(), b.stopReason(),
                    stats.averageFitness(), (System.nanoTime() - start) / 1e9);
            if (ga.saveBestTo != null) {
                toNetwork(stats.bestWeights(), ga.hiddenNeurons).save(ga.saveBestTo);
            }
        });
        if (ga.saveBestTo != null) {
            System.out.println("Best network saved to " + ga.saveBestTo
                    + "  (watch it: ./gradlew run --args=\"--ai " + ga.saveBestTo + "\")");
        }
    }
}
