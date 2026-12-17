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

import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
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
 *   <li>no arguments: the AI viewer (same as {@code --view}): watch the main program's trained AIs
 *       play. The teacher's 3-input AI has its own launcher, {@link ThreeInputMain}.</li>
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

        if (view) {
            openViewer("Ball Breaker - AI viewer", viewer(args, config), config);
            return;
        }
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Ball Breaker");
            controller.onNewGame();
            JPanel panel = new GamePanel(new BrickBreakerEngine(config), controller);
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
     * Open the AI viewer in its own window with these networks; L cycles through them in order.
     * Shared by this launcher (the main program's AIs) and {@link ThreeInputMain}.
     */
    public static void openViewer(String title, List<AiViewerPanel.Choice> choices, GameConfig config) {
        if (choices.isEmpty()) {
            throw new IllegalStateException("no networks to show; pass a file");
        }
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame(title);
            AiViewerPanel panel = new AiViewerPanel(new BrickBreakerEngine(config), choices);
            frame.add(panel);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            fitToScreen(frame, panel);
            frame.setVisible(true);
            panel.requestFocusInWindow();
        });
    }

    /**
     * The viewer is wider than many screens once display scaling is applied, so open it at a size
     * that fits the main screen (inside the taskbar), keeping its shape. After that the window is
     * yours to resize or maximize; the drawing scales to whatever size you choose.
     */
    private static void fitToScreen(JFrame frame, AiViewerPanel viewer) {
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setResizable(true);
        frame.pack();
        Insets border = frame.getInsets();
        double room = Math.min(
                (screen.width * 0.95 - border.left - border.right) / viewer.designWidth(),
                (screen.height * 0.95 - border.top - border.bottom) / viewer.designHeight());
        double scale = Math.min(1, room);
        viewer.setPreferredSize(new Dimension(
                (int) (viewer.designWidth() * scale), (int) (viewer.designHeight() * scale)));
        frame.setMinimumSize(new Dimension(480, 260));
        frame.pack();
        frame.setLocation(screen.x + (screen.width - frame.getWidth()) / 2,
                screen.y + (screen.height - frame.getHeight()) / 2);
    }

    /**
     * The AI viewer for {@code --view [file]}. With no file it starts with the bundled network
     * (known to play well); L switches to the other experiment networks, the network from before
     * aim training, and then your last training run's best.nnet if there is one.
     */
    /** The main program's networks for the viewer (the 3-input AI has its own launcher). */
    private static List<AiViewerPanel.Choice> viewer(String[] args, GameConfig config) {
        List<AiViewerPanel.Choice> choices = new ArrayList<>();
        if (args.length > 1) {
            choices.add(new AiViewerPanel.Choice(args[1], NeuralNetwork.createFromFile(args[1])));
        } else {
            BundledNetwork.load().ifPresent(n ->
                    choices.add(new AiViewerPanel.Choice("bundled: raw inputs + straight-line guess (best.nnet)", n)));
            // Today's experiments, then the AI that copied the teacher, so L can compare them.
            String[][] experiments = {
                {"/experiments/peeled-line.nnet", "peeled: straight-line guess, evolved on score"},
                {"/experiments/mix-peeled-cc10.nnet", "mix of peeled and CC10, evolved on score"},
                {"/experiments/ball-x-only.nnet", "no landing hint at all (ball x only)"},
                {"/experiments/imitation-landing.nnet", "previous: copied the teacher, heavy landing input"},
            };
            for (String[] e : experiments) {
                BundledNetwork.load(e[0]).ifPresent(n -> choices.add(new AiViewerPanel.Choice(e[1], n)));
            }
            BundledNetwork.load(BundledNetwork.BEFORE_AIMING).ifPresent(n ->
                    choices.add(new AiViewerPanel.Choice("before aim training", n)));
            BundledNetwork.load(BundledNetwork.SIX_INPUT).ifPresent(n ->
                    choices.add(new AiViewerPanel.Choice("six inputs, drills then games (six-input.nnet)", n)));
            File trained = new File("best.nnet");
            if (trained.isFile()) {
                try {
                    NeuralNetwork<?> n = NeuralNetwork.createFromFile(trained);
                    InputSet.forNetwork(n, config);
                    choices.add(new AiViewerPanel.Choice("best.nnet (your last training run)", n));
                } catch (RuntimeException e) {
                    System.err.println("Skipping " + trained.getAbsolutePath() + ": " + e.getMessage());
                }
            }
        }
        return choices;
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
