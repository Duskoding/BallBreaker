package duskis.ai;

import duskis.engine.Ball;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.engine.StepResult;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Compares training setups fairly. Each setup is trained once per GA seed (1000 networks x 30
 * generations unless overridden), and each champion is then tested on the same
 * {@link #TEST_GAMES} random starts, which are never used in training.
 *
 * <p>Two tests are run on every champion:
 * <ul>
 *   <li><b>Catch drill:</b> {@link #DRILLS} times, the paddle starts at a random spot and the ball
 *       is dropped from a random spot at a random downward angle (up to 60 degrees). Catch rate is
 *       the share it catches. Standing still catches only about as often as the paddle covers the
 *       screen. This measures catching on its own, without loops inflating the count.</li>
 *   <li><b>Full games:</b> {@link #TEST_GAMES} games under the original rules (bricks x 100 +
 *       paddle hits x 10, stop after 5 hits without a brick).</li>
 * </ul>
 *
 * <p>Usage: {@code ./gradlew experiments --args="'name key=value ...' 'name2 key=value ...'"}.
 * Keys: hidden, init, mutRate, mutStrength, elites, tournament, games, population, generations,
 * brick, paddle, life, stop, inputs (BASIC, HITS_SINCE_BRICK, BRICK_COLUMNS, HITS_AND_COLUMNS),
 * drillGens, drills, aimGens, aimDrills, aimCatch, aimHit, mixDrills, drillWeight, seeds (comma separated).
 * Results are also appended to {@code experiments.md}.
 */
public final class Experiments {
    public static final int TEST_GAMES = 500;
    public static final int DRILLS = 1000;
    private static final long AIM_DRILL_SEED = 3_000_000;
    private static final long TEST_SEED_BASE = 1_000_000;
    private static final long DRILL_SEED = 2_000_000;

    private Experiments() {
    }

    /** One trained champion's test results. */
    public record Result(String name, long gaSeed, int championGeneration, double lastGenAimRate,
                         double catchRate, double aimRate, double missesPerGame, double bricks,
                         double lostAllPercent, double wonPercent, double fitness, double seconds) {
    }

    public static void main(String[] args) {
        Path out = Path.of("experiments.md");
        for (String spec : args) {
            String[] parts = spec.trim().split("\\s+");
            String name = parts[0];
            GaConfig ga = new GaConfig();
            ga.saveBestTo = null;
            long[] seeds = {42, 7, 99};
            for (int i = 1; i < parts.length; i++) {
                String[] kv = parts[i].split("=", 2);
                if (kv[0].equals("seeds")) {
                    String[] list = kv[1].split(",");
                    seeds = new long[list.length];
                    for (int j = 0; j < list.length; j++) {
                        seeds[j] = Long.parseLong(list[j]);
                    }
                } else {
                    apply(ga, kv[0], kv[1]);
                }
            }
            List<Result> results = new ArrayList<>();
            for (long seed : seeds) {
                ga.seed = seed;
                Result r = run(name, ga);
                results.add(r);
                append(out, row(r));
                System.out.println(row(r));
            }
            Result mean = mean(name + " (mean)", results);
            append(out, row(mean));
            System.out.println(row(mean));
        }
    }

    static void apply(GaConfig ga, String key, String value) {
        switch (key) {
            case "hidden" -> ga.hiddenNeurons = Integer.parseInt(value);
            case "init" -> ga.initialWeightRange = Double.parseDouble(value);
            case "mutRate" -> ga.mutationRate = Double.parseDouble(value);
            case "mutStrength" -> ga.mutationStrength = Double.parseDouble(value);
            case "elites" -> ga.eliteCount = Integer.parseInt(value);
            case "tournament" -> ga.tournamentSize = Integer.parseInt(value);
            case "games" -> ga.gamesPerNetwork = Integer.parseInt(value);
            case "population" -> ga.populationSize = Integer.parseInt(value);
            case "generations" -> ga.generations = Integer.parseInt(value);
            case "brick" -> ga.rules.pointsPerBrick = Integer.parseInt(value);
            case "paddle" -> ga.rules.pointsPerPaddleHit = Integer.parseInt(value);
            case "life" -> ga.rules.pointsPerLifeLost = Integer.parseInt(value);
            case "stop" -> ga.rules.maxPaddleHitsWithoutBrick = Integer.parseInt(value);
            case "inputs" -> ga.inputSet = InputSet.valueOf(value);
            case "from" -> ga.startFrom = value;
            case "target" -> ga.rules.pointsPerTargetBrick = Integer.parseInt(value);
            case "streak" -> ga.rules.pointsPerTargetStreak = Integer.parseInt(value);
            case "aim" -> ga.rules.pointsPerAimCloseness = Integer.parseInt(value);
            case "noise" -> ga.actionNoise = Double.parseDouble(value);
            case "teacher" -> ga.teacherWeight = Double.parseDouble(value);
            case "landingFade" -> ga.landingFadeGenerations = Integer.parseInt(value);
            case "accelGens" -> ga.earlyAccelGenerations = Integer.parseInt(value);
            case "mixWith" -> ga.mixWith = value;
            case "earlyAccel" -> ga.earlyAccel = Double.parseDouble(value);
            case "fadeTo" -> ga.landingFadeToStraightLine = value.equals("line");
            case "teacherFade" -> ga.teacherFadeGenerations = Integer.parseInt(value);
            case "landingDropout" -> ga.landingDropout = Double.parseDouble(value);
            case "noTarget" -> ga.noTargetGames = Integer.parseInt(value);
            case "drillGens" -> ga.drillGenerations = Integer.parseInt(value);
            case "drills" -> ga.drillsPerNetwork = Integer.parseInt(value);
            case "aimGens" -> ga.aimDrillGenerations = Integer.parseInt(value);
            case "aimDrills" -> ga.aimDrillsPerNetwork = Integer.parseInt(value);
            case "aimCatch" -> ga.aimCatchPoints = Integer.parseInt(value);
            case "aimHit" -> ga.aimHitPoints = Integer.parseInt(value);
            case "mixDrills" -> ga.mixedDrillsPerNetwork = Integer.parseInt(value);
            case "drillWeight" -> ga.drillWeight = Double.parseDouble(value);
            default -> throw new IllegalArgumentException("unknown key: " + key);
        }
    }

    /** Train one champion with these settings and test it. */
    public static Result run(String name, GaConfig ga) {
        GameConfig game = new GameConfig();
        long start = System.nanoTime();
        TrainingResult trained = new GeneticTrainer(ga, game).train(stats -> { });
        double seconds = (System.nanoTime() - start) / 1e9;
        NeuralController champion = new NeuralController(GeneticTrainer.toNetwork(trained.champion(), ga, game));
        List<GenerationStats> history = trained.history();
        double[] lastBest = history.get(history.size() - 1).bestWeights();
        double lastGenAim = aimRate(new NeuralController(GeneticTrainer.toNetwork(lastBest, ga, game)));
        Result r = test(name, ga.seed, champion, seconds);
        return new Result(r.name(), r.gaSeed(), trained.championGeneration(), lastGenAim, r.catchRate(),
                r.aimRate(), r.missesPerGame(), r.bricks(), r.lostAllPercent(), r.wonPercent(), r.fitness(),
                r.seconds());
    }

    /** Test a player on the fixed catch drills and test games. */
    public static Result test(String name, long gaSeed, Controller player, double seconds) {
        double catchRate = catchRate(player);
        double aimRate = aimRate(player);

        FitnessEvaluator original = new FitnessEvaluator(new BrickBreakerEngine());
        long misses = 0;
        long bricks = 0;
        int lostAll = 0;
        int won = 0;
        long fitness = 0;
        for (int i = 0; i < TEST_GAMES; i++) {
            Evaluation e = original.play(player, TEST_SEED_BASE + i);
            misses += e.livesLost();
            bricks += e.bricksHit();
            fitness += e.fitness();
            if (e.stopReason() == Evaluation.StopReason.OUT_OF_LIVES) {
                lostAll++;
            } else if (e.stopReason() == Evaluation.StopReason.WON) {
                won++;
            }
        }
        return new Result(name, gaSeed, 0, Double.NaN, catchRate, aimRate, (double) misses / TEST_GAMES,
                (double) bricks / TEST_GAMES,
                100.0 * lostAll / TEST_GAMES, 100.0 * won / TEST_GAMES, (double) fitness / TEST_GAMES, seconds);
    }

    /** Share of {@link #DRILLS} random drops the player catches (same drops for every player). */
    public static double catchRate(Controller player) {
        CatchDrill drill = new CatchDrill(new BrickBreakerEngine());
        Random random = new Random(DRILL_SEED);
        int caught = 0;
        for (int i = 0; i < DRILLS; i++) {
            if (drill.caught(player, random)) {
                caught++;
            }
        }
        return (double) caught / DRILLS;
    }

    /** Share of {@link #DRILLS} aim drills where the return shot hits a brick (same drills for every player). */
    public static double aimRate(Controller player) {
        AimDrill drill = new AimDrill(new BrickBreakerEngine());
        Random random = new Random(AIM_DRILL_SEED);
        int hits = 0;
        for (int i = 0; i < DRILLS; i++) {
            if (drill.run(player, random.nextLong()) == AimDrill.Outcome.HIT_BRICK) {
                hits++;
            }
        }
        return (double) hits / DRILLS;
    }

    static Result mean(String name, List<Result> rs) {
        return new Result(name, -1, 0,
                rs.stream().mapToDouble(Result::lastGenAimRate).average().orElse(0),
                rs.stream().mapToDouble(Result::catchRate).average().orElse(0),
                rs.stream().mapToDouble(Result::aimRate).average().orElse(0),
                rs.stream().mapToDouble(Result::missesPerGame).average().orElse(0),
                rs.stream().mapToDouble(Result::bricks).average().orElse(0),
                rs.stream().mapToDouble(Result::lostAllPercent).average().orElse(0),
                rs.stream().mapToDouble(Result::wonPercent).average().orElse(0),
                rs.stream().mapToDouble(Result::fitness).average().orElse(0),
                rs.stream().mapToDouble(Result::seconds).sum());
    }

    public static String row0(Result r) {
        return row(r);
    }

    static String row(Result r) {
        return String.format(Locale.ROOT,
                "| %s | %s | %s | %.1f%% | %.1f%% | %.1f%% | %.2f | %.1f | %.0f%% | %.0f%% | %.0f | %.0f s |",
                r.name(), r.gaSeed() < 0 ? "all" : Long.toString(r.gaSeed()),
                r.championGeneration() > 0 ? Integer.toString(r.championGeneration()) : "-",
                100 * r.lastGenAimRate(), 100 * r.catchRate(), 100 * r.aimRate(),
                r.missesPerGame(), r.bricks(), r.lostAllPercent(), r.wonPercent(), r.fitness(),
                r.seconds());
    }

    private static void append(Path file, String line) {
        try {
            if (!Files.exists(file)) {
                Files.writeString(file, "| Setup | GA seed | Champion gen | Aim drill (last gen best)"
                        + " | Catch drill | Aim drill | Misses/game | Bricks/game"
                        + " | Lost all lives | Won | Fitness (original rules) | Train time |\n"
                        + "|---|---|---|---|---|---|---|---|---|---|---|---|\n");
            }
            Files.writeString(file, line + "\n", StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
