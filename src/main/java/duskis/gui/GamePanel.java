package duskis.gui;

import duskis.engine.Ball;
import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Controller;
import duskis.engine.Paddle;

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
import java.awt.event.KeyListener;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * A window onto a running game. It draws the engine's state and, once per frame, asks the
 * {@link Controller} for a move. All game rules live in {@link BrickBreakerEngine}; nothing here
 * affects how the game plays, so the same engine runs identically with or without this panel.
 */
public final class GamePanel extends JPanel {
    private static final Color[] ROW_COLORS = {
        new Color(0xE74C3C), new Color(0xE67E22), new Color(0xF1C40F),
        new Color(0x2ECC71), new Color(0x3498DB), new Color(0x9B59B6),
    };

    private final BrickBreakerEngine engine;
    private final Controller controller;

    public GamePanel(BrickBreakerEngine engine, Controller controller) {
        this.engine = engine;
        this.controller = controller;
        setPreferredSize(new Dimension((int) engine.config().width, (int) engine.config().height));
        setBackground(new Color(0x14161F));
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

        for (Brick b : engine.bricks()) {
            if (!b.alive) {
                continue;
            }
            g2.setColor(ROW_COLORS[b.row % ROW_COLORS.length]);
            g2.fill(new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 6, 6));
        }

        drawPaddle(g2, engine.paddle());

        Ball ball = engine.ball();
        g2.setColor(Color.WHITE);
        g2.fill(new Ellipse2D.Double(ball.x - ball.radius, ball.y - ball.radius, ball.radius * 2, ball.radius * 2));

        drawHud(g2);
    }

    /** Draw the paddle with a gently concave (dipped) top so the bounce behaviour is visible. */
    private void drawPaddle(Graphics2D g2, Paddle p) {
        double edgeTop = p.y - 4;
        double middleTop = p.y + 2;
        // A quadratic curve's midpoint is (start + 2 * control + end) / 4; solve for control.
        double control = 2 * middleTop - edgeTop;
        Path2D.Double shape = new Path2D.Double();
        shape.moveTo(p.left(), p.y + p.height);
        shape.lineTo(p.left(), edgeTop);
        shape.quadTo(p.x, control, p.right(), edgeTop);
        shape.lineTo(p.right(), p.y + p.height);
        shape.closePath();
        g2.setColor(new Color(0xECF0F1));
        g2.fill(shape);
        g2.setColor(new Color(0x95A5A6));
        g2.setStroke(new BasicStroke(1.5f));
        g2.draw(shape);
    }

    private void drawHud(Graphics2D g2) {
        g2.setColor(Color.LIGHT_GRAY);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g2.drawString("Score: " + engine.score(), 20, 30);
        String lives = "Lives: " + engine.lives();
        g2.drawString(lives, getWidth() - 20 - g2.getFontMetrics().stringWidth(lives), 30);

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
