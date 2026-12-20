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
            if (ga.mixWith != null) {
                // A mix: the first parent's inputs, both parents' hidden neurons side by side.
                ga.inputSet = InputSet.forNetwork(startNetwork, game);
                ga.hiddenNeurons = startHidden + NeuralNetwork.createFromFile(ga.mixWith).getLayerAt(1)
                        .getNeuronsCount() - 1;
            }
        }
        int genes = NetworkFactory.weightCount(ga.hiddenNeurons, ga.inputSet, game);
        // The raw sets are not BASIC plus extras: all their inputs start random.
        int[] extraInputWeights = ga.zeroExtraInputWeights && ga.inputSet != InputSet.RAW_TARGET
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
        NeuralNetwork<?> mixA = ga.mixWith == null ? null : loadStart();
        NeuralNetwork<?> mixB = ga.mixWith == null ? null : NeuralNetwork.createFromFile(ga.mixWith);
        for (int i = 0; i < population.length; i++) {
            if (mixA != null) {
                // Generation 1: both pure parents, then blends with random mixing weights, mutated.
                double share = i == 0 ? 1 : i == 1 ? 0 : random.nextDouble();
                double[] mix = toDoubles(NetworkFactory.merge(mixA, mixB, ga.inputSet, game, share, 1 - share)
                        .getWeights());
                population[i] = i < 2 ? mix : mutate(mix, null);
                continue;
            }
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

        // The game's own paddle acceleration; an early curriculum may change it for a while.
        final double finalAccel = game.paddleAcceleration;
        List<GenerationStats> history = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(ga.threads);
        // Neuroph networks and engines aren't thread-safe, so every worker thread gets its own.
        ThreadLocal<Worker> workers = ThreadLocal.withInitial(Worker::new);
        try {
            for (int gen = 1; gen <= ga.generations; gen++) {
                currentTeacherWeight = teacherWeightFor(gen);
                currentLandingBlend = landingBlendFor(gen);
                game.paddleAcceleration = gen <= ga.earlyAccelGenerations ? ga.earlyAccel : finalAccel;
                Stage stage = gen <= ga.drillGenerations ? Stage.CATCH_DRILLS
                        : gen <= ga.drillGenerations + ga.aimDrillGenerations ? Stage.AIM_DRILLS : Stage.GAMES;
                long[] seeds = randomSeeds(stage == Stage.CATCH_DRILLS ? ga.drillsPerNetwork
                        : stage == Stage.AIM_DRILLS ? ga.aimDrillsPerNetwork : ga.gamesPerNetwork);
                long[] mixedDrills = randomSeeds(stage == Stage.GAMES ? ga.mixedDrillsPerNetwork : 0);
                Score[] scores = evaluateAll(population, seeds, stage, mixedDrills, pool, workers);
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
            game.paddleAcceleration = finalAccel;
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

    private static double[] toDoubles(Double[] values) {
        double[] out = new double[values.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = values[i];
        }
        return out;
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
        long[] mixedDrills = randomSeeds(ga.mixedDrillsPerNetwork > 0 ? ga.validationGames : 0);
        double[][] candidates = history.stream().map(GenerationStats::bestWeights).toArray(double[][]::new);
        Score[] scores = evaluateAll(candidates, seeds, Stage.GAMES, mixedDrills, pool, workers);
        int best = 0;
        for (int i = 1; i < scores.length; i++) {
            // Later generations win ties.
            if (scores[i].fitness() >= scores[best].fitness()) {
                best = i;
            }
        }
        return new TrainingResult(history, candidates[best].clone(), history.get(best).generation(), scores[best]);
    }

    /** What networks are scored on in a generation. */
    private enum Stage {
        CATCH_DRILLS,
        AIM_DRILLS,
        GAMES
    }

    private Score[] evaluateAll(double[][] population, long[] seeds, Stage stage, long[] mixedDrills,
                                ExecutorService pool, ThreadLocal<Worker> workers) {
        List<Future<Score>> futures = new ArrayList<>(population.length);
        for (double[] genome : population) {
            Callable<Score> task = () -> workers.get().evaluate(genome, seeds, stage, mixedDrills);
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

    /** One per thread: a reusable network, controller and engine. */
    /** Teacher bonus weight in effect this generation (read by the worker threads). */
    private volatile double currentTeacherWeight;
    /** How far the landing input is faded out this generation (read by the worker threads). */
    private volatile double currentLandingBlend;

    private double landingBlendFor(int gen) {
        if (ga.landingFadeGenerations <= 0) {
            return 0;
        }
        return Math.min(1, (gen - 1) / (double) ga.landingFadeGenerations);
    }

    private double teacherWeightFor(int gen) {
        if (ga.teacherWeight <= 0) {
            return 0;
        }
        if (ga.teacherFadeGenerations <= 0) {
            return ga.teacherWeight;
        }
        return ga.teacherWeight * Math.max(0, 1 - (gen - 1) / (double) ga.teacherFadeGenerations);
    }

    private final class Worker {
        private final NeuralNetwork<?> network = NetworkFactory.create(ga.hiddenNeurons, ga.inputSet, game);
        private final NeuralController controller = new NeuralController(network);
        private final BrickBreakerEngine engine = new BrickBreakerEngine(game);
        private final FitnessEvaluator evaluator = new FitnessEvaluator(engine, ga.rules);
        private final CatchDrill drill = new CatchDrill(engine);
        private final AimDrill aimDrill = new AimDrill(engine);
        private final BrickBreakerEngine noTargetEvaluatorEngine = new BrickBreakerEngine(withoutTargets(game));
        private final FitnessEvaluator noTargetEvaluator = new FitnessEvaluator(noTargetEvaluatorEngine, ga.rules);

        /** The network, or the network with random moves mixed in when actionNoise is on. */
        private Controller player(long seed) {
            return ga.actionNoise > 0 ? new NoisyController(controller, ga.actionNoise, seed) : controller;
        }

        /** One training game, with landing dropout and the teacher bonus when they are on. */
        private Evaluation playGame(int i, long seed) {
            boolean dropped = ga.landingDropout > 0
                    && new Random(seed ^ 0x5DEECE66DL).nextDouble() < ga.landingDropout;
            controller.setLandingBlend(dropped ? 1 : currentLandingBlend);
            controller.setFadeToStraightLine(ga.landingFadeToStraightLine);
            double weight = currentTeacherWeight;
            Controller p = player(seed);
            TeacherAgreement watched = weight > 0 ? new TeacherAgreement(p) : null;
            Evaluation e = (isNoTargetGame(i) ? noTargetEvaluator : evaluator).play(
                    watched != null ? watched : p, seed);
            if (watched == null) {
                return e;
            }
            int bonus = (int) Math.round(weight * watched.agreement());
            return new Evaluation(e.fitness() + bonus, e.bricksHit(), e.paddleHits(), e.livesLost(), e.steps(),
                    e.stopReason(), e.targetsHit());
        }

        Score evaluate(double[] genome, long[] seeds, Stage stage, long[] mixedDrills) {
            network.setWeights(genome);
            // The no-target engine plays on a copy of the game settings: keep its paddle in step.
            noTargetEvaluatorEngine.config().paddleAcceleration = game.paddleAcceleration;
            List<Evaluation> games = new ArrayList<>(seeds.length);
            for (int i = 0; i < seeds.length; i++) {
                long seed = seeds[i];
                Evaluation e = switch (stage) {
                    case CATCH_DRILLS -> drill.evaluate(controller, seed);
                    case AIM_DRILLS -> aimDrill.evaluate(controller, seed, ga.aimCatchPoints, ga.aimHitPoints);
                    default -> playGame(i, seed);
                };
                games.add(e);
            }
            controller.setHideLanding(false);
            if (mixedDrills.length == 0) {
                return Score.of(games);
            }
            int caught = 0;
            for (long seed : mixedDrills) {
                if (drill.caught(controller, seed)) {
                    caught++;
                }
            }
            return Score.mixed(games, caught, mixedDrills.length, ga.drillWeight);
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
                + ga.drillsPerNetwork + " per network)" : "")
                + (ga.aimDrillGenerations > 0 ? " | then " + ga.aimDrillGenerations + " generations: aim drills ("
                + ga.aimDrillsPerNetwork + " per network, catch " + ga.aimCatchPoints + ", hit "
                + ga.aimHitPoints + ")" : "")
                + (ga.mixedDrillsPerNetwork > 0 ? " | then games + " + ga.mixedDrillsPerNetwork
                + " drills per network (drill weight " + ga.drillWeight + ")" : ""));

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
