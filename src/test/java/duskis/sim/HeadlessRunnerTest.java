package duskis.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import duskis.engine.GameConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class HeadlessRunnerTest {

    @Test
    void playsThousandGamesWithoutWindow() {
        HeadlessRunner runner = new HeadlessRunner(new GameConfig(), HeadlessRunner.DEFAULT_MAX_STEPS);
        List<GameResult> results = runner.playMany(new TrackingBot(1), 1000);
        assertEquals(1000, results.size());
        for (GameResult r : results) {
            assertTrue(r.steps() > 0);
        }
        assertTrue(results.stream().anyMatch(r -> r.outcome() == GameResult.Outcome.WON), "bot should win some games");
    }

    @Test
    void sameSeedGivesSameResults() {
        HeadlessRunner runner = new HeadlessRunner(new GameConfig(), HeadlessRunner.DEFAULT_MAX_STEPS);
        assertEquals(runner.playMany(new TrackingBot(7), 20), runner.playMany(new TrackingBot(7), 20));
    }

    @Test
    void differentGamesPlayOutDifferently() {
        HeadlessRunner runner = new HeadlessRunner(new GameConfig(), HeadlessRunner.DEFAULT_MAX_STEPS);
        List<GameResult> results = runner.playMany(new TrackingBot(3), 20);
        assertTrue(results.stream().map(GameResult::steps).distinct().count() > 1);
    }

    /** The engine, headless runner and AI training must never depend on GUI code (AWT, Swing, or our gui package). */
    @Test
    void engineAndSimulationHaveNoGuiCode() throws IOException {
        for (String pkg : List.of("engine", "sim", "ai")) {
            try (Stream<Path> files = Files.walk(Path.of("src/main/java/duskis", pkg))) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    String source = Files.readString(file);
                    for (String banned : List.of("java.awt", "javax.swing", "duskis.gui")) {
                        assertTrue(!source.contains(banned), file + " must not use " + banned);
                    }
                }
            }
        }
    }
}
