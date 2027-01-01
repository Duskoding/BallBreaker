package duskis;

import duskis.ai.BundledNetwork;
import duskis.engine.GameConfig;
import duskis.gui.AiViewerPanel;

import java.util.ArrayList;
import java.util.List;
import org.neuroph.core.NeuralNetwork;

/**
 * Opens the AI viewer with only the teacher's 3-input AI: ball x, paddle x, and the angle from
 * the paddle to the target brick, trained by evolution alone (no player to copy, no calculated hints).
 *
 * <p>L switches between its three training rounds, so you can see how it improved:
 * <ol>
 *   <li>the final network (round 3, bundled as {@code three-input.nnet}),</li>
 *   <li>round 2 (12 hidden neurons, 10 games per network),</li>
 *   <li>round 1 (from scratch, 8 hidden neurons).</li>
 * </ol>
 * Run with {@code ./gradlew runThree}, or {@code ./gradlew runThree -Pnet=some.nnet} for a file.
 */
public final class ThreeInputMain {
    private ThreeInputMain() {
    }

    public static void main(String[] args) {
        GameConfig config = new GameConfig();
        config.seed = System.nanoTime();
        Main.openViewer("Ball Breaker - 3-input AI", choices(args), config);
    }

    /** The 3-input AI's rounds, newest first, or just the given file. */
    static List<AiViewerPanel.Choice> choices(String[] args) {
        List<AiViewerPanel.Choice> choices = new ArrayList<>();
        if (args.length > 0) {
            choices.add(new AiViewerPanel.Choice(args[0], NeuralNetwork.createFromFile(args[0])));
            return choices;
        }
        String[][] rounds = {
            {BundledNetwork.THREE_INPUT, "3 inputs, final (round 3)"},
            {"/experiments/three-input-round2.nnet", "3 inputs, round 2 (12 hidden, 10 games)"},
            {"/experiments/three-input-round1.nnet", "3 inputs, round 1 (from scratch)"},
        };
        for (String[] round : rounds) {
            BundledNetwork.load(round[0]).ifPresent(n -> choices.add(new AiViewerPanel.Choice(round[1], n)));
        }
        return choices;
    }
}
