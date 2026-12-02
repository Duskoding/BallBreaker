package duskis;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.gui.GamePanel;
import duskis.gui.KeyboardController;
import duskis.sim.TrackingBot;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Opens the game window. Pass {@code --bot} to watch the scripted bot play instead of playing
 * yourself. To play many games with no window, use {@link duskis.sim.HeadlessRunner} instead.
 */
public class Main {
    public static void main(String[] args) {
        boolean bot = args.length > 0 && args[0].equals("--bot");
        SwingUtilities.invokeLater(() -> {
            Controller controller = bot ? new TrackingBot(System.nanoTime()) : new KeyboardController();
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
}
