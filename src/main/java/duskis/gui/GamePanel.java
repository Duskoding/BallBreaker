package duskis.gui;

import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * A window onto a running game. It draws the engine's state and, once per frame, asks the
 * {@link Controller} for a move. All game rules live in {@link BrickBreakerEngine}; nothing here
 * affects how the game plays, so the same engine runs identically with or without this panel.
 */
public final class GamePanel extends JPanel {
    private final BrickBreakerEngine engine;
    private final Controller controller;

    public GamePanel(BrickBreakerEngine engine, Controller controller) {
        this.engine = engine;
        this.controller = controller;
        setPreferredSize(new Dimension((int) engine.config().width, (int) engine.config().height));
        setBackground(GameRenderer.BACKGROUND);
        setFocusable(true);
        if (controller instanceof KeyListener keys) {
            addKeyListener(keys);
        } else if (controller instanceof AssistController assist) {
            addKeyListener(assist.keyboard());
        }
        addKeyListener(new RestartKey());

        int frameMillis = (int) Math.round(engine.config().dt * 1000);
        new Timer(frameMillis, e -> tick()).start();
    }

    private void tick() {
        engine.step(controller.decide(engine));
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        GameRenderer.drawWorld(g2, engine);

        drawHud(g2);
    }

    private void drawHud(Graphics2D g2) {
        g2.setColor(Color.LIGHT_GRAY);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        String score = "Score: " + engine.score();
        g2.drawString(score, 20, 30);
        String lives = "Lives: " + engine.lives();
        g2.drawString(lives, getWidth() - 20 - g2.getFontMetrics().stringWidth(lives), 30);
        GameRenderer.drawStreak(g2, engine, 20 + g2.getFontMetrics().stringWidth(score));

        String message = switch (engine.status()) {
            case WON -> "You win!  Press R to play again";
            case GAME_OVER -> "Game over  Press R to play again";
            default -> null;
        };
        if (message == null && controller instanceof AssistController assist && assist.aiInControl()) {
            g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
            g2.setColor(new Color(0x7F8C8D));
            String hint = "AI playing - press Left / Right to take over";
            g2.drawString(hint, (getWidth() - g2.getFontMetrics().stringWidth(hint)) / 2, getHeight() - 8);
        }
        if (message != null) {
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(Color.WHITE);
            g2.drawString(message, (getWidth() - fm.stringWidth(message)) / 2, getHeight() / 2 + 60);
        }
    }

    private final class RestartKey extends KeyAdapter {
        @Override
        public void keyPressed(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.VK_R && engine.isOver()) {
                engine.reset();
                controller.onNewGame();
            }
        }
    }
}
