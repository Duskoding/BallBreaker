package duskis;

import duskis.ai.BundledNetwork;
import duskis.ai.InputSet;
import duskis.ai.NeuralController;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.GameConfig;
import duskis.gui.AiViewerPanel;
import duskis.gui.AssistController;
import duskis.gui.GamePanel;
import duskis.gui.KeyboardController;
import duskis.sim.TrackingBot;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.neuroph.core.NeuralNetwork;

/**
 * Opens the game window.
 * <ul>
 *   <li>no arguments: the AI viewer (same as {@code --view}): watch the trained AI play</li>
 *   <li>{@code --play}: you play with the keyboard</li>
 *   <li>{@code --assist}: you play, and when you stop pressing keys the trained AI
 *       (src/main/resources/best.nnet) takes over (off by default until the AI is better)</li>
 *   <li>{@code --ai [file]}: watch a neural network play (default: the bundled one)</li>
 *   <li>{@code --bot}: watch the scripted bot</li>
 *   <li>{@code --view [file]}: watch a trained network play with its neurons and weights shown
 *       live beside the game (default: the bundled network; L switches to best.nnet from your last training run)</li>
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
        boolean view = args.length == 0 || args[0].equals("--view");
        Controller controller = view ? null : chooseController(args, config);

        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Ball Breaker");
            JPanel panel;
            if (view) {
                frame.setTitle("Ball Breaker - AI viewer");
                panel = viewer(args, config);
            } else {
                controller.onNewGame();
                panel = new GamePanel(new BrickBreakerEngine(config), controller);
            }
            frame.add(panel);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setResizable(false);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.requestFocusInWindow();
        });
    }

    /**
     * The AI viewer for {@code --view [file]}. With no file it starts with the bundled network
     * (known to play well); your last training run's best.nnet, if there is one, is a press of L away.
     */
    private static AiViewerPanel viewer(String[] args, GameConfig config) {
        List<AiViewerPanel.Choice> choices = new ArrayList<>();
        if (args.length > 1) {
            choices.add(new AiViewerPanel.Choice(args[1], NeuralNetwork.createFromFile(args[1])));
        } else {
            BundledNetwork.load().ifPresent(n ->
                    choices.add(new AiViewerPanel.Choice("bundled (src/main/resources/best.nnet)", n)));
            File trained = new File("best.nnet");
            if (trained.isFile()) {
                try {
                    NeuralNetwork<?> n = NeuralNetwork.createFromFile(trained);
                    InputSet.forInputCount(n.getInputsCount(), config);
                    choices.add(new AiViewerPanel.Choice("best.nnet (your last training run)", n));
                } catch (RuntimeException e) {
                    System.err.println("Skipping " + trained.getAbsolutePath() + ": " + e.getMessage());
                }
            }
        }
        if (choices.isEmpty()) {
            throw new IllegalStateException("no bundled network and no best.nnet; pass a file");
        }
        return new AiViewerPanel(new BrickBreakerEngine(config), choices);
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
