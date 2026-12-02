package duskis;

import duskis.ai.NeuralController;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.gui.GamePanel;
import duskis.gui.KeyboardController;
import duskis.sim.TrackingBot;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.neuroph.core.NeuralNetwork;

/**
 * Opens the game window.
 * <ul>
 *   <li>no arguments: play with the keyboard</li>
 *   <li>{@code --bot}: watch the scripted bot</li>
 *   <li>{@code --ai best.nnet}: watch a trained neural network</li>
 * </ul>
 * To play many games with no window, use {@link duskis.sim.HeadlessRunner} or
 * {@link duskis.ai.GeneticTrainer} instead.
 */
public class Main {
    public static void main(String[] args) {
        Controller controller = chooseController(args);
        SwingUtilities.invokeLater(() -> {
            controller.onNewGame();
            JFrame frame = new JFrame("Ball Breaker");
            GamePanel panel = new GamePanel(new BrickBreakerEngine(), controller);
            frame.add(panel);
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setResizable(false);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
            panel.requestFocusInWindow();
        });
    }

    private static Controller chooseController(String[] args) {
        if (args.length > 0 && args[0].equals("--bot")) {
            return new TrackingBot(System.nanoTime());
        }
        if (args.length > 0 && args[0].equals("--ai")) {
            String file = args.length > 1 ? args[1] : "best.nnet";
            return new NeuralController(NeuralNetwork.createFromFile(file));
        }
        return new KeyboardController();
    }
}
