package duskis.ai;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;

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
 *       screen.</li>
 *   <li><b>Full games:</b> {@link #TEST_GAMES} games with target bricks, scored by the original
 *       formula (bricks x 100 + paddle hits x 10, stop after 5 hits without a brick), plus how
 *       often it aims at the target: the share of bricks broken that were targets, and the share
 *       of return shots that hit the target.</li>
 * </ul>
 *
 * <p>Usage: {@code ./gradlew experiments --args="'name key=value ...' 'name2 key=value ...'"}.
 * Keys: hidden, init, mutRate, mutStrength, elites, tournament, games, population, generations,
 * brick, paddle, life, stop, target, streak, inputs (an {@link InputSet}), from, noTarget,
 * landingFade, fadeTo, drillGens, drills, seeds (comma separated). Results are also appended to
 * {@code experiments.md}.
 */
public final class Experiments {
    public static final int TEST_GAMES = 500;
    public static final int DRILLS = 1000;
    private static final long TEST_SEED_BASE = 1_000_000;
    private static final long DRILL_SEED = 2_000_000;

    private Experiments() {
    }

    /** One trained champion's test results. */
    public record Result(String name, long gaSeed, int championGeneration, double catchRate, double targetShare,
                         double shotAccuracy, double missesPerGame, double bricks, double wonPercent,
                         double fitness, double seconds) {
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
            case "landingFade" -> ga.landingFadeGenerations = Integer.parseInt(value);
            case "fadeTo" -> ga.landingFadeToStraightLine = value.equals("line");
            case "noTarget" -> ga.noTargetGames = Integer.parseInt(value);
            case "drillGens" -> ga.drillGenerations = Integer.parseInt(value);
            case "drills" -> ga.drillsPerNetwork = Integer.parseInt(value);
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
        Result r = test(name, ga.seed, champion, seconds);
        return new Result(r.name(), r.gaSeed(), trained.championGeneration(), r.catchRate(), r.targetShare(),
                r.shotAccuracy(), r.missesPerGame(), r.bricks(), r.wonPercent(), r.fitness(), r.seconds());
    }

    /** Test a player on the fixed catch drills and test games. */
    public static Result test(String name, long gaSeed, Controller player, double seconds) {
        final double catchRate = catchRate(player);
        TrainingRules original = new TrainingRules();
        original.pointsPerTargetBrick = 0;
        original.pointsPerTargetStreak = 0;
        BrickBreakerEngine engine = new BrickBreakerEngine();
        FitnessEvaluator evaluator = new FitnessEvaluator(engine, original);
        long misses = 0;
        long bricks = 0;
        long targets = 0;
        long shots = 0;
        long onTarget = 0;
        int won = 0;
        long fitness = 0;
        for (int i = 0; i < TEST_GAMES; i++) {
            Evaluation e = evaluator.play(player, TEST_SEED_BASE + i);
            misses += e.livesLost();
            bricks += e.bricksHit();
            targets += e.targetsHit();
            shots += engine.shotsTaken();
            onTarget += engine.shotsOnTarget();
            fitness += e.fitness();
            if (e.stopReason() == Evaluation.StopReason.WON) {
                won++;
            }
        }
        return new Result(name, gaSeed, 0, catchRate, (double) targets / Math.max(1, bricks),
                (double) onTarget / Math.max(1, shots), (double) misses / TEST_GAMES, (double) bricks / TEST_GAMES,
                100.0 * won / TEST_GAMES, (double) fitness / TEST_GAMES, seconds);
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

    static Result mean(String name, List<Result> rs) {
        return new Result(name, -1, 0,
                rs.stream().mapToDouble(Result::catchRate).average().orElse(0),
                rs.stream().mapToDouble(Result::targetShare).average().orElse(0),
                rs.stream().mapToDouble(Result::shotAccuracy).average().orElse(0),
                rs.stream().mapToDouble(Result::missesPerGame).average().orElse(0),
                rs.stream().mapToDouble(Result::bricks).average().orElse(0),
                rs.stream().mapToDouble(Result::wonPercent).average().orElse(0),
                rs.stream().mapToDouble(Result::fitness).average().orElse(0),
                rs.stream().mapToDouble(Result::seconds).sum());
    }

    static String row(Result r) {
        return String.format(Locale.ROOT,
                "| %s | %s | %s | %.1f%% | %.1f%% | %.1f%% | %.2f | %.1f | %.0f%% | %.0f | %.0f s |",
                r.name(), r.gaSeed() < 0 ? "all" : Long.toString(r.gaSeed()),
                r.championGeneration() > 0 ? Integer.toString(r.championGeneration()) : "-",
                100 * r.catchRate(), 100 * r.targetShare(), 100 * r.shotAccuracy(),
                r.missesPerGame(), r.bricks(), r.wonPercent(), r.fitness(), r.seconds());
    }

    private static void append(Path file, String line) {
        try {
            if (!Files.exists(file)) {
                Files.writeString(file, "| Setup | GA seed | Champion gen | Catch drill | Targets % of bricks"
                        + " | Shots on target | Misses/game | Bricks/game | Won | Fitness (original formula)"
                        + " | Train time |\n|---|---|---|---|---|---|---|---|---|---|---|\n");
            }
            Files.writeString(file, line + "\n", StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
