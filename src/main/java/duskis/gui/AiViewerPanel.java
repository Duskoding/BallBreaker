package duskis.gui;

import duskis.ai.InputSet;
import duskis.ai.NeuralController;
import duskis.engine.Action;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameConfig;
import duskis.engine.GameStatus;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JPanel;
import javax.swing.Timer;
import org.neuroph.core.Connection;
import org.neuroph.core.Layer;
import org.neuroph.core.NeuralNetwork;
import org.neuroph.core.Neuron;
import org.neuroph.nnet.comp.neuron.BiasNeuron;

/**
 * Watch a trained network play, and see the network itself while it does.
 *
 * <p>Left: the game. Right: every neuron and connection of the network. Connections are
 * orange for positive weights and blue for negative ones; thicker = bigger weight, brighter =
 * more signal flowing through it right now. Neurons are coloured by their current output.
 * The output the AI picked this step is outlined.
 *
 * <p>Keys: Space pause, N step once (while paused), + / - speed, R new game,
 * A toggle auto-restart, W toggle showing every weight vs. only the active ones,
 * L switch to the next network (e.g. bundled vs. your last training run),
 * S toggle paddle smoothing (drawing only; see {@link PaddleSmoother}).
 */
public final class AiViewerPanel extends JPanel {
    private static final int NET_WIDTH = 520;
    private static final int STATS_HEIGHT = 125;
    private static final double[] SPEEDS = {0.25, 0.5, 1, 2, 4, 8, 16, 64};
    private static final String[] OUTPUT_LABELS = {"LEFT", "RIGHT", "STOP"};
    private static final Color POSITIVE = new Color(0xF39C12);
    private static final Color NEGATIVE = new Color(0x3498DB);
    private static final Color TEXT = new Color(0xBDC3C7);
    private static final Color DIM = new Color(0x7F8C8D);
    private static final int AUTO_RESTART_FRAMES = 60;

    /** How long the paddle can stay put before the viewer says the AI isn't moving it. */
    private static final int STILL_WARNING_STEPS = 180;

    /** A network the viewer can show, and where it came from. */
    public record Choice(String source, NeuralNetwork<?> network) {
    }

    private final BrickBreakerEngine engine;
    private final List<Choice> choices;
    private int choiceIndex;
    /** Frames left to show the "now playing" banner after L switches networks. */
    private int switchBannerFrames;
    private static final int SWITCH_BANNER_FRAMES = 120;
    private NeuralController ai;
    private NeuralNetwork<?> network;
    private String source;
    private String[] inputLabels;
    private InputSet inputSet;
    private int stepsPaddleStill;
    /** Draws the paddle without the AI's frame-to-frame twitching. The game itself is unaffected. */
    private final PaddleSmoother paddleSmoother = new PaddleSmoother(12, 0.12);
    private boolean smoothPaddle = true;
    private final int gameWidth;
    private final int gameHeight;

    private int speedIndex = 2;
    private double stepBudget;
    private boolean paused;
    private boolean autoRestart = true;
    private boolean showAllWeights = true;
    private int framesSinceOver;
    private Action lastAction = Action.NONE;

    private int gamesFinished;
    private int wins;
    private long totalScore;
    private int bestScore;

    public AiViewerPanel(BrickBreakerEngine engine, List<Choice> choices) {
        if (choices.isEmpty()) {
            throw new IllegalArgumentException("no network to show");
        }
        this.engine = engine;
        this.choices = List.copyOf(choices);
        GameConfig config = engine.config();
        use(0);
        this.gameWidth = (int) config.width;
        this.gameHeight = (int) config.height;

        setPreferredSize(new Dimension(designWidth(), gameHeight));
        setBackground(GameRenderer.BACKGROUND);
        setFocusable(true);
        addKeyListener(new Keys());

        // Run once so the network shows real values before the first frame.
        newGame();
        int frameMillis = (int) Math.round(config.dt * 1000);
        new Timer(frameMillis, e -> frame()).start();
    }

    /** Width of the whole picture (game plus network) before it is scaled to fit the window. */
    public int designWidth() {
        return gameWidth + NET_WIDTH;
    }

    /** Height of the whole picture before it is scaled to fit the window. */
    public int designHeight() {
        return gameHeight;
    }

    private void use(int index) {
        Choice choice = choices.get(index);
        choiceIndex = index;
        network = choice.network();
        source = choice.source();
        ai = new NeuralController(network);
        inputSet = InputSet.forNetwork(network, engine.config());
        inputLabels = inputSet.labels(engine.config());
        System.out.println("AI viewer: playing " + source);
    }

    private void frame() {
        if (switchBannerFrames > 0) {
            switchBannerFrames--;
        }
        if (engine.isOver()) {
            if (autoRestart && ++framesSinceOver >= AUTO_RESTART_FRAMES) {
                newGame();
            }
            repaint();
            return;
        }
        if (!paused) {
            stepBudget += SPEEDS[speedIndex];
            while (stepBudget >= 1 && !engine.isOver()) {
                stepBudget -= 1;
                stepOnce();
            }
        }
        paddleSmoother.update(engine.paddle().x);
        repaint();
    }

    private void stepOnce() {
        double before = engine.paddle().x;
        lastAction = ai.decide(engine);
        engine.step(lastAction);
        stepsPaddleStill = engine.paddle().x == before ? stepsPaddleStill + 1 : 0;
        if (engine.isOver()) {
            gamesFinished++;
            totalScore += engine.score();
            bestScore = Math.max(bestScore, engine.score());
            if (engine.status() == GameStatus.WON) {
                wins++;
            }
            framesSinceOver = 0;
            stepBudget = 0;
        }
    }

    private void newGame() {
        engine.reset();
        ai.onNewGame();
        lastAction = ai.decide(engine);
        framesSinceOver = 0;
        stepBudget = 0;
        stepsPaddleStill = 0;
        paddleSmoother.reset(engine.paddle().x);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Everything is drawn at its normal size and then scaled to fit the window, keeping its
        // shape, so the viewer works on any screen size and when the window is resized.
        double scale = Math.min(getWidth() / (double) designWidth(), getHeight() / (double) gameHeight);
        g2.translate((getWidth() - designWidth() * scale) / 2, (getHeight() - gameHeight * scale) / 2);
        g2.scale(scale, scale);

        Graphics2D game = (Graphics2D) g2.create(0, 0, gameWidth, gameHeight);
        GameRenderer.drawWorld(game, engine, smoothPaddle ? paddleSmoother.drawnX() : engine.paddle().x);
        drawGameHud(game);
        game.dispose();

        g2.setColor(new Color(0x1C1F2B));
        g2.fillRect(gameWidth, 0, NET_WIDTH, gameHeight);
        g2.setColor(new Color(0x2C3E50));
        g2.drawLine(gameWidth, 0, gameWidth, gameHeight);

        Graphics2D net = (Graphics2D) g2.create(gameWidth, 0, NET_WIDTH, gameHeight);
        drawStats(net);
        drawNetwork(net);
        net.dispose();
    }

    private void drawGameHud(Graphics2D g2) {
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g2.setColor(Color.LIGHT_GRAY);
        String score = "Score: " + engine.score();
        g2.drawString(score, 20, 30);
        String lives = "Lives: " + engine.lives();
        g2.drawString(lives, gameWidth - 20 - g2.getFontMetrics().stringWidth(lives), 30);
        GameRenderer.drawStreak(g2, engine, 20 + g2.getFontMetrics().stringWidth(score));
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g2.setColor(Color.LIGHT_GRAY);

        String arrow = switch (lastAction) {
            case LEFT -> "←";
            case RIGHT -> "→";
            default -> "■";
        };
        g2.setColor(POSITIVE);
        g2.drawString("AI: " + arrow, gameWidth / 2 - 20, 30);

        String message = null;
        if (engine.isOver()) {
            message = (engine.status() == GameStatus.WON ? "AI won!" : "Game over")
                    + (autoRestart ? "  (next game starting)" : "  Press R for a new game");
        } else if (paused) {
            message = "Paused  (Space to resume, N to step)";
        }
        if (!engine.isOver() && stepsPaddleStill >= STILL_WARNING_STEPS) {
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
            g2.setColor(new Color(0xF1C40F));
            String warn = "This AI isn't moving the paddle (it keeps picking "
                    + (lastAction == Action.NONE ? "STOP" : lastAction) + ")";
            String hint = choices.size() > 1 ? "Press L to try the other network" : "Try a better-trained network";
            g2.drawString(warn, (gameWidth - g2.getFontMetrics().stringWidth(warn)) / 2, gameHeight / 2 + 110);
            g2.drawString(hint, (gameWidth - g2.getFontMetrics().stringWidth(hint)) / 2, gameHeight / 2 + 132);
        }
        if (switchBannerFrames > 0) {
            drawSwitchBanner(g2);
        }
        if (message != null) {
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(Color.WHITE);
            g2.drawString(message, (gameWidth - fm.stringWidth(message)) / 2, gameHeight / 2 + 60);
        }
    }

    /** Which network this is, e.g. "AI 2/8: peeled ...", or "AI: name" when there is only one. */
    private String networkTitle() {
        return choices.size() > 1 ? "AI " + (choiceIndex + 1) + "/" + choices.size() + ": " + source : "AI: " + source;
    }

    /** "Now playing" across the game for a moment after L, so a switch can't be missed. */
    private void drawSwitchBanner(Graphics2D g2) {
        String line1 = "Now playing network " + (choiceIndex + 1) + " of " + choices.size() + "  (L for the next)";
        Font big = new Font(Font.SANS_SERIF, Font.BOLD, 20);
        Font name = fitFont(g2, source, Font.BOLD, 22, gameWidth - 60);
        int boxH = 76;
        int boxY = gameHeight / 2 - 70;
        g2.setColor(new Color(0, 0, 0, 170));
        g2.fillRoundRect(20, boxY, gameWidth - 40, boxH, 14, 14);
        g2.setFont(big);
        g2.setColor(Color.LIGHT_GRAY);
        g2.drawString(line1, (gameWidth - g2.getFontMetrics().stringWidth(line1)) / 2, boxY + 28);
        g2.setFont(name);
        g2.setColor(Color.WHITE);
        g2.drawString(source, (gameWidth - g2.getFontMetrics().stringWidth(source)) / 2, boxY + 60);
    }

    /** The largest font (from {@code size} down to 10) in which {@code text} fits {@code width}. */
    private static Font fitFont(Graphics2D g2, String text, int style, int size, int width) {
        Font font = new Font(Font.SANS_SERIF, style, size);
        while (size > 10 && g2.getFontMetrics(font).stringWidth(text) > width) {
            size--;
            font = new Font(Font.SANS_SERIF, style, size);
        }
        return font;
    }

    private void drawStats(Graphics2D g2) {
        int x = 16;
        String title = networkTitle();
        g2.setFont(fitFont(g2, title, Font.BOLD, 15, NET_WIDTH - 2 * x));
        g2.setColor(Color.WHITE);
        g2.drawString(title, x, 24);

        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g2.setColor(TEXT);
        int hidden = network.getLayersCount() > 2 ? countReal(network.getLayerAt(1)) : 0;
        g2.drawString(String.format("%d inputs (%s)  →  %d hidden  →  %d outputs   |   %d weights",
                network.getInputsCount(), inputSet, hidden, network.getOutputsCount(),
                network.getWeights().length), x, 44);
        String avg = gamesFinished == 0 ? "-" : String.valueOf(totalScore / gamesFinished);
        g2.drawString(String.format("Games: %d   Wins: %d   Avg score: %s   Best: %d   Step: %d",
                gamesFinished, wins, avg, bestScore, engine.stepCount()), x, 62);
        g2.drawString(String.format("Speed: %sx%s   Auto-restart: %s   Smooth paddle: %s",
                fmtSpeed(SPEEDS[speedIndex]), paused ? " (paused)" : "", autoRestart ? "on" : "off",
                smoothPaddle ? "on" : "off"), x, 80);
        g2.setColor(DIM);
        g2.drawString("Space pause · N step · +/- speed · R new game · A auto-restart", x, 98);
        g2.drawString("W weights · L switch network · S smooth paddle", x, 114);
    }

    private void drawNetwork(Graphics2D g2) {
        List<List<Neuron>> layers = new ArrayList<>();
        for (Layer layer : network.getLayers()) {
            List<Neuron> neurons = new ArrayList<>();
            for (Neuron n : layer.getNeurons()) {
                neurons.add(n);
            }
            layers.add(neurons);
        }
        int top = STATS_HEIGHT + 10;
        int bottom = gameHeight - 20;
        int labelSpace = 105;
        int left = labelSpace + 10;
        int right = NET_WIDTH - 70;

        Map<Neuron, double[]> pos = new IdentityHashMap<>();
        for (int l = 0; l < layers.size(); l++) {
            List<Neuron> neurons = layers.get(l);
            double x = layers.size() == 1 ? left : left + (right - left) * l / (double) (layers.size() - 1);
            double gap = (bottom - top) / (double) neurons.size();
            for (int i = 0; i < neurons.size(); i++) {
                pos.put(neurons.get(i), new double[] {x, top + gap * (i + 0.5)});
            }
        }
        double radius = Math.max(4, Math.min(11, (bottom - top) / (double) maxSize(layers) / 2.6));

        double maxWeight = 1e-9;
        for (double w : network.getWeights()) {
            maxWeight = Math.max(maxWeight, Math.abs(w));
        }

        // Connections first so neurons are drawn on top.
        for (List<Neuron> neurons : layers) {
            for (Neuron to : neurons) {
                double[] p2 = pos.get(to);
                for (Connection c : to.getInputConnections()) {
                    double[] p1 = pos.get(c.getFromNeuron());
                    if (p1 == null) {
                        continue;
                    }
                    double w = c.getWeight().getValue();
                    double signal = Math.abs(w * c.getFromNeuron().getOutput()) / maxWeight;
                    double strength = Math.abs(w) / maxWeight;
                    float alpha = showAllWeights
                            ? (float) Math.min(1, 0.08 + 0.35 * strength + 0.6 * signal)
                            : (float) Math.min(1, signal * 1.2);
                    if (alpha < 0.03) {
                        continue;
                    }
                    g2.setColor(withAlpha(w >= 0 ? POSITIVE : NEGATIVE, alpha));
                    g2.setStroke(new BasicStroke((float) (0.5 + 3 * strength)));
                    g2.draw(new Line2D.Double(p1[0], p1[1], p2[0], p2[1]));
                }
            }
        }

        Font small = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
        Font bold = new Font(Font.SANS_SERIF, Font.BOLD, 12);
        int inputIndex = 0;
        int chosen = chosenOutput();
        for (int l = 0; l < layers.size(); l++) {
            boolean isInput = l == 0;
            boolean isOutput = l == layers.size() - 1;
            List<Neuron> neurons = layers.get(l);
            for (int i = 0; i < neurons.size(); i++) {
                Neuron n = neurons.get(i);
                double[] p = pos.get(n);
                double out = n.getOutput();
                final boolean bias = n instanceof BiasNeuron;

                g2.setColor(activationColor(out));
                Ellipse2D circle = new Ellipse2D.Double(p[0] - radius, p[1] - radius, radius * 2, radius * 2);
                g2.fill(circle);
                g2.setStroke(new BasicStroke(isOutput && i == chosen ? 3f : 1f));
                g2.setColor(isOutput && i == chosen ? Color.WHITE : new Color(0x566573));
                g2.draw(circle);

                g2.setFont(small);
                FontMetrics fm = g2.getFontMetrics();
                String value = String.format("%+.2f", out);
                if (isInput) {
                    String label = bias ? "bias" : inputIndex < inputLabels.length ? inputLabels[inputIndex++] : "";
                    g2.setColor(bias ? DIM : TEXT);
                    g2.drawString(label, (int) (p[0] - radius - 6 - fm.stringWidth(label + "  " + value)),
                            (int) p[1] + 4);
                    g2.setColor(DIM);
                    g2.drawString(value, (int) (p[0] - radius - 6 - fm.stringWidth(value)), (int) p[1] + 4);
                } else if (isOutput) {
                    g2.setFont(i == chosen ? bold : small);
                    g2.setColor(i == chosen ? Color.WHITE : TEXT);
                    String label = i < OUTPUT_LABELS.length ? OUTPUT_LABELS[i] : "out " + i;
                    g2.drawString(label, (int) (p[0] + radius + 6), (int) p[1] - 1);
                    g2.setFont(small);
                    g2.setColor(DIM);
                    g2.drawString(value, (int) (p[0] + radius + 6), (int) p[1] + 12);
                } else if (bias) {
                    g2.setColor(DIM);
                    g2.drawString("bias", (int) (p[0] - fm.stringWidth("bias") / 2), (int) (p[1] + radius + 11));
                }
            }
        }
    }

    private int chosenOutput() {
        return switch (lastAction) {
            case LEFT -> NeuralController.OUT_LEFT;
            case RIGHT -> NeuralController.OUT_RIGHT;
            default -> NeuralController.OUT_STOP;
        };
    }

    private static int countReal(Layer layer) {
        int count = 0;
        for (Neuron n : layer.getNeurons()) {
            if (!(n instanceof BiasNeuron)) {
                count++;
            }
        }
        return count;
    }

    private static int maxSize(List<List<Neuron>> layers) {
        int max = 1;
        for (List<Neuron> l : layers) {
            max = Math.max(max, l.size());
        }
        return max;
    }

    /** Dark grey at 0, orange towards +1, blue towards -1. */
    private static Color activationColor(double value) {
        double t = Math.max(-1, Math.min(1, value));
        Color base = new Color(0x2C3E50);
        Color target = t >= 0 ? POSITIVE : NEGATIVE;
        double a = Math.abs(t);
        return new Color(
                (int) (base.getRed() + (target.getRed() - base.getRed()) * a),
                (int) (base.getGreen() + (target.getGreen() - base.getGreen()) * a),
                (int) (base.getBlue() + (target.getBlue() - base.getBlue()) * a));
    }

    private static Color withAlpha(Color c, float alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(Math.max(0, Math.min(1, alpha)) * 255));
    }

    private static String fmtSpeed(double s) {
        return s == Math.rint(s) ? String.valueOf((int) s) : String.valueOf(s);
    }

    private final class Keys extends KeyAdapter {
        @Override
        public void keyPressed(KeyEvent e) {
            switch (e.getKeyCode()) {
                case KeyEvent.VK_SPACE -> paused = !paused;
                case KeyEvent.VK_N -> {
                    if (paused && !engine.isOver()) {
                        stepOnce();
                    }
                }
                case KeyEvent.VK_PLUS, KeyEvent.VK_EQUALS, KeyEvent.VK_ADD, KeyEvent.VK_UP ->
                        speedIndex = Math.min(SPEEDS.length - 1, speedIndex + 1);
                case KeyEvent.VK_MINUS, KeyEvent.VK_SUBTRACT, KeyEvent.VK_DOWN ->
                        speedIndex = Math.max(0, speedIndex - 1);
                case KeyEvent.VK_R -> newGame();
                case KeyEvent.VK_A -> autoRestart = !autoRestart;
                case KeyEvent.VK_W -> showAllWeights = !showAllWeights;
                case KeyEvent.VK_S -> smoothPaddle = !smoothPaddle;
                case KeyEvent.VK_L -> {
                    if (choices.size() > 1) {
                        use((choiceIndex + 1) % choices.size());
                        switchBannerFrames = SWITCH_BANNER_FRAMES;
                        gamesFinished = 0;
                        wins = 0;
                        totalScore = 0;
                        bestScore = 0;
                        newGame();
                    }
                }
                default -> {
                }
            }
            repaint();
        }
    }
}
