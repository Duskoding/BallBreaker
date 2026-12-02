package duskis;

import duskis.ai.BundledNetwork;
import duskis.ai.NeuralController;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.gui.AssistController;
import duskis.gui.GamePanel;
import duskis.gui.KeyboardController;
import duskis.sim.TrackingBot;

import java.util.Optional;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.neuroph.core.NeuralNetwork;

/**
 * Opens the game window.
 * <ul>
 *   <li>no arguments: you play with the keyboard</li>
 *   <li>{@code --assist}: you play, and when you stop pressing keys the trained AI
 *       (src/main/resources/best.nnet) takes over (off by default until the AI is better)</li>
 *   <li>{@code --ai [file]}: watch a neural network play (default: the bundled one)</li>
 *   <li>{@code --bot}: watch the scripted bot</li>
 * </ul>
 * To play many games with no window, use {@link duskis.sim.HeadlessRunner} or
 * {@link duskis.ai.GeneticTrainer} instead.
 */
public class Main {
    /** How long (seconds) with no key pressed before the AI takes over. */
    private static final double AI_TAKEOVER_SECONDS = 1.0;

    public static void main(String[] args) {
        GameConfig config = new GameConfig();
        // A different random paddle start every time the game is launched.
        config.seed = System.nanoTime();
        Controller controller = chooseController(args, config);

        SwingUtilities.invokeLater(() -> {
            controller.onNewGame();
            JFrame frame = new JFrame("Ball Breaker");
            GamePanel panel = new GamePanel(new BrickBreakerEngine(config), controller);
            frame.add(panel);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setResizable(false);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.requestFocusInWindow();
        });
    }

    private static Controller chooseController(String[] args, GameConfig config) {
        String mode = args.length > 0 ? args[0] : "";
        switch (mode) {
            case "--bot":
                return new TrackingBot(config.seed);
            case "--assist":
                Optional<NeuralNetwork<?>> ai = BundledNetwork.load();
                if (ai.isEmpty()) {
                    System.err.println("No trained network bundled; keyboard only.");
                    return new KeyboardController();
                }
                return new AssistController(new KeyboardController(), new NeuralController(ai.get()),
                        AI_TAKEOVER_SECONDS, config.dt);
            case "--ai":
                if (args.length > 1) {
                    return new NeuralController(NeuralNetwork.createFromFile(args[1]));
                }
                return new NeuralController(BundledNetwork.load()
                        .orElseThrow(() -> new IllegalStateException("no bundled network; pass a file")));
            default:
                return new KeyboardController();
        }
    }
}
