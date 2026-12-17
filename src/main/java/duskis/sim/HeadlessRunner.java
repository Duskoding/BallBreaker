package duskis.sim;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.engine.GameStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Plays games with no window at all, as fast as the CPU allows.
 * This is the entry point an AI will use to practise thousands of games.
 *
 * <p>Run it with {@code ./gradlew runHeadless} (defaults to 1000 games) or
 * {@code ./gradlew runHeadless --args="5000"}.
 */
public final class HeadlessRunner {
    /** Step limit per game: 100,000 steps is about 28 minutes of game time at 60 steps/second. */
    public static final long DEFAULT_MAX_STEPS = 100_000;

    private final GameConfig config;
    private final long maxStepsPerGame;

    public HeadlessRunner(GameConfig config, long maxStepsPerGame) {
        this.config = config;
        this.maxStepsPerGame = maxStepsPerGame;
    }

    /** Play one full game from a fresh board. */
    public GameResult playOne(BrickBreakerEngine engine, Controller controller) {
        engine.reset();
        controller.onNewGame();
        while (!engine.isOver() && engine.stepCount() < maxStepsPerGame) {
            engine.step(controller.decide(engine));
        }
        GameResult.Outcome outcome;
        if (engine.status() == GameStatus.WON) {
            outcome = GameResult.Outcome.WON;
        } else if (engine.status() == GameStatus.GAME_OVER) {
            outcome = GameResult.Outcome.LOST;
        } else {
            outcome = GameResult.Outcome.TIMED_OUT;
        }
        int broken = engine.totalBricks() - engine.bricksRemaining();
        return new GameResult(outcome, engine.score(), broken, engine.stepCount());
    }

    /** Play {@code games} games in a row with the same controller, reusing one engine. */
    public List<GameResult> playMany(Controller controller, int games) {
        BrickBreakerEngine engine = new BrickBreakerEngine(config);
        List<GameResult> results = new ArrayList<>(games);
        for (int i = 0; i < games; i++) {
            results.add(playOne(engine, controller));
        }
        return results;
    }

    public static void main(String[] args) {
        int games = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
        HeadlessRunner runner = new HeadlessRunner(new GameConfig(), DEFAULT_MAX_STEPS);

        long start = System.nanoTime();
        List<GameResult> results = runner.playMany(new TrackingBot(42), games);
        double seconds = (System.nanoTime() - start) / 1e9;

        printSummary(results, seconds);
    }

    private static void printSummary(List<GameResult> results, double seconds) {
        int won = 0;
        int lost = 0;
        int timedOut = 0;
        long totalScore = 0;
        long totalBricks = 0;
        long totalSteps = 0;
        int bestScore = 0;
        for (GameResult r : results) {
            switch (r.outcome()) {
                case WON -> won++;
                case LOST -> lost++;
                default -> timedOut++;
            }
            totalScore += r.score();
            totalBricks += r.bricksBroken();
            totalSteps += r.steps();
            bestScore = Math.max(bestScore, r.score());
        }
        int n = Math.max(1, results.size());
        System.out.printf(Locale.ROOT, "Played %d games in %.2f s (%.0f games/s, %.0f steps/s)%n",
                results.size(), seconds, results.size() / seconds, totalSteps / seconds);
        System.out.printf(Locale.ROOT, "  won: %d   lost: %d   timed out: %d%n", won, lost, timedOut);
        System.out.printf(Locale.ROOT, "  avg score: %.1f   best score: %d   avg bricks broken: %.1f%n",
                (double) totalScore / n, bestScore, (double) totalBricks / n);
        System.out.printf(Locale.ROOT, "  avg game length: %.0f steps (%.1f s of game time)%n",
                (double) totalSteps / n, (double) totalSteps / n / 60.0);
    }
}
