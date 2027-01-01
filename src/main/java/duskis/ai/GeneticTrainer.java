package duskis.ai;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import org.neuroph.core.NeuralNetwork;

/**
 * Trains Neuroph networks to play with a genetic algorithm. No GUI is involved.
 *
 * <p>Each network's weights are its genome. Every generation, each network plays
 * {@code gamesPerNetwork} games (all networks get the same random paddle starts, which change
 * every generation) and its fitness is the average (see {@link FitnessEvaluator}). The next
 * generation is made of:
 * <ul>
 *   <li>the top {@code eliteCount} networks, copied unchanged, and</li>
 *   <li>children: two parents picked by tournament selection, their weights mixed gene by gene
 *       (uniform crossover), then a few weights randomly nudged (mutation).</li>
 * </ul>
 *
 * <p>Because each generation plays different starts, scores from different generations can't be
 * compared directly. So at the end every generation's winner plays the same
 * {@code validationGames} fresh games, and the best of those is the champion.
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

    /** Run every generation, pick the champion, and return the results. */
    public TrainingResult train(Consumer<GenerationStats> onGeneration) {
        if (ga.startFrom != null) {
            // Never shrink a trained network: grow the hidden layer to the starting network's size.
            NeuralNetwork<?> startNetwork = loadStart();
            int startHidden = startNetwork.getLayerAt(1).getNeuronsCount() - 1;
            ga.hiddenNeurons = Math.max(ga.hiddenNeurons, startHidden);
            // Nor drop its inputs: if it sees more than this run's input set, use its input set.
            if (startNetwork.getInputsCount() > ga.inputSet.size(game)) {
                ga.inputSet = InputSet.forNetwork(startNetwork, game);
            }
        }
        int genes = NetworkFactory.weightCount(ga.hiddenNeurons, ga.inputSet, game);
        // The raw sets are not BASIC plus extras: all their inputs start random.
        int[] extraInputWeights = ga.zeroExtraInputWeights
                && ga.inputSet != InputSet.RAW_LINE
                ? NetworkFactory.weightsFromInputs(NetworkFactory.create(ga.hiddenNeurons, ga.inputSet, game),
                        NetworkFactory.INPUTS)
                : new int[0];
        boolean[] frozenWeights = new boolean[genes];
        for (int index : extraInputWeights) {
            frozenWeights[index] = true;
        }
        double[][] population = new double[ga.populationSize][];
        double[] start = ga.startFrom == null ? null : startingGenome();
        for (int i = 0; i < population.length; i++) {
            if (start != null) {
                // Generation 1: the trained network itself, and mutated copies of it.
                population[i] = i == 0 ? start.clone() : mutate(start.clone(), null);
                continue;
            }
            population[i] = randomGenome(genes);
            for (int index : extraInputWeights) {
                population[i][index] = 0;
            }
        }

        List<GenerationStats> history = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(ga.threads);
        // Neuroph networks and engines aren't thread-safe, so every worker thread gets its own.
        ThreadLocal<Worker> workers = ThreadLocal.withInitial(Worker::new);
        try {
            for (int gen = 1; gen <= ga.generations; gen++) {
                currentLandingBlend = landingBlendFor(gen);
                boolean drills = gen <= ga.drillGenerations;
                long[] seeds = randomSeeds(drills ? ga.drillsPerNetwork : ga.gamesPerNetwork);
                Score[] scores = evaluateAll(population, seeds, drills, pool, workers);
                Integer[] ranking = rank(scores);

                double average = Arrays.stream(scores).mapToDouble(Score::fitness).average().orElse(0);
                GenerationStats stats = new GenerationStats(gen, scores[ranking[0]], average,
                        population[ranking[0]].clone());
                history.add(stats);
                onGeneration.accept(stats);

                if (gen < ga.generations) {
                    // Extra-input weights stay frozen while networks practise on full-board catch
                    // drills, where those inputs never change and so nothing could select them.
                    boolean nextIsCatchDrills = gen + 1 <= ga.drillGenerations;
                    population = nextGeneration(population, scores, ranking,
                            nextIsCatchDrills ? frozenWeights : null);
                }
            }
            return pickChampion(history, pool, workers);
        } finally {
            pool.shutdown();
        }
    }

    /** The weights of {@link GaConfig#startFrom}, moved into a network with this run's inputs. */
    private NeuralNetwork<?> loadStart() {
        return ga.startFrom.equals("bundled")
                ? BundledNetwork.load().orElseThrow(() -> new IllegalStateException("no bundled network"))
                : NeuralNetwork.createFromFile(ga.startFrom);
    }

    private double[] startingGenome() {
        NeuralNetwork<?> trained = loadStart();
        return NetworkFactory.transplant(trained, NetworkFactory.create(ga.hiddenNeurons, ga.inputSet, game),
                random, ga.initialWeightRange);
    }

    /** Re-test every generation's winner on the same fresh games and keep the best. */
    private TrainingResult pickChampion(List<GenerationStats> history, ExecutorService pool,
                                        ThreadLocal<Worker> workers) {
        long[] seeds = randomSeeds(ga.validationGames);
        if (ga.landingFadeGenerations > 0) {
            // The point of a fade is to end up without the landing input: pick on that.
            currentLandingBlend = 1;
        }
        double[][] candidates = history.stream().map(GenerationStats::bestWeights).toArray(double[][]::new);
        Score[] scores = evaluateAll(candidates, seeds, false, pool, workers);
        int best = 0;
        for (int i = 1; i < scores.length; i++) {
            // Later generations win ties.
            if (scores[i].fitness() >= scores[best].fitness()) {
                best = i;
            }
        }
        return new TrainingResult(history, candidates[best].clone(), history.get(best).generation(), scores[best]);
    }

    /** Score every network: on catch drills ({@code drills}) or on games. */
    private Score[] evaluateAll(double[][] population, long[] seeds, boolean drills, ExecutorService pool,
                                ThreadLocal<Worker> workers) {
        List<Future<Score>> futures = new ArrayList<>(population.length);
        for (double[] genome : population) {
            Callable<Score> task = () -> workers.get().evaluate(genome, seeds, drills);
            futures.add(pool.submit(task));
        }
        Score[] scores = new Score[population.length];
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
    private static Integer[] rank(Score[] scores) {
        Integer[] order = new Integer[scores.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingDouble((Integer i) -> scores[i].fitness()).reversed());
        return order;
    }

    /** Breed the next generation. Weights marked in {@code frozen} (may be null) are not mutated. */
    private double[][] nextGeneration(double[][] population, Score[] scores, Integer[] ranking, boolean[] frozen) {
        double[][] next = new double[population.length][];
        int elites = Math.min(ga.eliteCount, population.length);
        for (int i = 0; i < elites; i++) {
            next[i] = population[ranking[i]].clone();
        }
        for (int i = elites; i < next.length; i++) {
            double[] mum = population[tournament(scores)];
            double[] dad = population[tournament(scores)];
            next[i] = mutate(crossover(mum, dad), frozen);
        }
        return next;
    }

    private int tournament(Score[] scores) {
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

    private double[] mutate(double[] genome, boolean[] frozen) {
        for (int i = 0; i < genome.length; i++) {
            if (random.nextDouble() < ga.mutationRate) {
                // Always draw, so freezing doesn't change the random sequence for other weights.
                double nudge = random.nextGaussian() * ga.mutationStrength;
                if (frozen == null || !frozen[i]) {
                    genome[i] += nudge;
                }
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

    private long[] randomSeeds(int count) {
        long[] seeds = new long[count];
        for (int i = 0; i < count; i++) {
            seeds[i] = random.nextLong();
        }
        return seeds;
    }

    /** Builds a Neuroph network (original 6 inputs) from a genome. */
    public static NeuralNetwork<?> toNetwork(double[] genome, int hiddenNeurons) {
        NeuralNetwork<?> network = NetworkFactory.create(hiddenNeurons);
        network.setWeights(genome);
        return network;
    }

    /** Builds a Neuroph network from a genome trained with these settings. */
    public static NeuralNetwork<?> toNetwork(double[] genome, GaConfig ga, GameConfig game) {
        NeuralNetwork<?> network = NetworkFactory.create(ga.hiddenNeurons, ga.inputSet, game);
        network.setWeights(genome);
        if (ga.landingFadeGenerations > 0 && ga.inputSet.hasRealLanding()) {
            // Faded out: the network now expects the stand-in in that slot, not the prediction.
            network.setLabel((ga.landingFadeToStraightLine ? InputSet.TARGET_LINE : InputSet.TARGET_BALL_X).name());
        }
        return network;
    }

    /** Whether game number {@code i} of a network's games is played with target bricks off. */
    private boolean isNoTargetGame(int i) {
        return ga.noTargetGames > 0 && i % Math.max(1, ga.gamesPerNetwork) < ga.noTargetGames;
    }

    private static GameConfig withoutTargets(GameConfig game) {
        GameConfig c = game.copy();
        c.targetBrick = false;
        return c;
    }

    /** How far the landing input is faded out this generation (read by the worker threads). */
    private volatile double currentLandingBlend;

    private double landingBlendFor(int gen) {
        if (ga.landingFadeGenerations <= 0) {
            return 0;
        }
        return Math.min(1, (gen - 1) / (double) ga.landingFadeGenerations);
    }

    /** One per thread: a reusable network, controller and engine. */
    private final class Worker {
        private final NeuralNetwork<?> network = NetworkFactory.create(ga.hiddenNeurons, ga.inputSet, game);
        private final NeuralController controller = new NeuralController(network);
        private final BrickBreakerEngine engine = new BrickBreakerEngine(game);
        private final FitnessEvaluator evaluator = new FitnessEvaluator(engine, ga.rules);
        private final CatchDrill drill = new CatchDrill(engine);
        private final FitnessEvaluator noTargetEvaluator = new FitnessEvaluator(
                new BrickBreakerEngine(withoutTargets(game)), ga.rules);

        /** One training game, with the landing input faded by this generation's amount. */
        private Evaluation playGame(int i, long seed) {
            controller.setLandingBlend(currentLandingBlend);
            controller.setFadeToStraightLine(ga.landingFadeToStraightLine);
            return (isNoTargetGame(i) ? noTargetEvaluator : evaluator).play(controller, seed);
        }

        Score evaluate(double[] genome, long[] seeds, boolean drills) {
            network.setWeights(genome);
            List<Evaluation> games = new ArrayList<>(seeds.length);
            for (int i = 0; i < seeds.length; i++) {
                games.add(drills ? drill.evaluate(controller, seeds[i]) : playGame(i, seeds[i]));
            }
            return Score.of(games);
        }
    }

    /**
     * {@code ./gradlew train}, {@code ./gradlew train --args="<population> <generations> <games>"}, or with
     * settings such as {@code ./gradlew train --args="drillGens=30 seed=7"}.
     */
    public static void main(String[] args) {
        GaConfig ga = new GaConfig();
        GameConfig game = new GameConfig();
        // Positional: population, generations, games per network. Or key=value settings,
        // the same keys as Experiments (e.g. drillGens=30 stop=20 seed=7), plus accel (the
        // paddle's acceleration; 0 = full speed at once) and out (where to save).
        int position = 0;
        for (String arg : args) {
            if (arg.contains("=")) {
                String[] kv = arg.split("=", 2);
                if (kv[0].equals("seed")) {
                    ga.seed = Long.parseLong(kv[1]);
                } else if (kv[0].equals("accel")) {
                    game.paddleAcceleration = Double.parseDouble(kv[1]);
                } else if (kv[0].equals("out")) {
                    ga.saveBestTo = kv[1];
                } else {
                    Experiments.apply(ga, kv[0], kv[1]);
                }
                continue;
            }
            int value = Integer.parseInt(arg);
            switch (position++) {
                case 0 -> ga.populationSize = value;
                case 1 -> ga.generations = value;
                default -> ga.gamesPerNetwork = value;
            }
        }
        System.out.printf(Locale.ROOT,
                "Training %d networks x %d generations, %d games each (%d hidden neurons, %d weights, %d threads)%n",
                ga.populationSize, ga.generations, ga.gamesPerNetwork, ga.hiddenNeurons,
                NetworkFactory.weightCount(ga.hiddenNeurons, ga.inputSet, game), ga.threads);
        System.out.println("Inputs: " + ga.inputSet + " | paddle acceleration " + game.paddleAcceleration
                + " | rules: " + ga.rules
                + (ga.startFrom != null ? " | starting from " + ga.startFrom : "")
                + (ga.noTargetGames > 0 ? " | " + ga.noTargetGames + " of every " + ga.gamesPerNetwork
                + " games without target bricks" : "")
                + (ga.drillGenerations > 0 ? " | first " + ga.drillGenerations + " generations: catch drills ("
                + ga.drillsPerNetwork + " per network)" : ""));

        long start = System.nanoTime();
        TrainingResult result = new GeneticTrainer(ga, game).train(stats -> {
            Score b = stats.best();
            System.out.printf(Locale.ROOT,
                    "gen %2d | best %7.1f (bricks %4.1f, targets %4.1f, paddle hits %4.1f) | avg %7.1f | %5.1f s%n",
                    stats.generation(), b.fitness(), b.bricksHit(), b.targetsHit(), b.paddleHits(),
                    stats.averageFitness(), (System.nanoTime() - start) / 1e9);
            if (ga.saveBestTo != null) {
                toNetwork(stats.bestWeights(), ga, game).save(ga.saveBestTo);
            }
        });

        Score c = result.championScore();
        System.out.printf(Locale.ROOT,
                "Champion: generation %d, over %d new games: avg fitness %.1f (bricks %.1f, targets %.1f,"
                        + " paddle hits %.1f)%n",
                result.championGeneration(), ga.validationGames, c.fitness(), c.bricksHit(), c.targetsHit(),
                c.paddleHits());
        if (ga.saveBestTo != null) {
            toNetwork(result.champion(), ga, game).save(ga.saveBestTo);
            System.out.println("Saved to " + ga.saveBestTo
                    + ". To make it the AI that ships with the game, copy it to src/main/resources/best.nnet");
        }
    }
}
