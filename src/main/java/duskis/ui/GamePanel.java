package duskis.ui;

import duskis.engine.Action;
import duskis.engine.Ball;
import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.GameStatus;
import duskis.engine.Paddle;
import duskis.engine.StepResult;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * Draws the engine's state and turns keyboard/mouse input into engine actions.
 * All game logic lives in {@link BrickBreakerEngine}; this class only renders it and adds
 * visual/audio feedback.
 */
public final class GamePanel extends JPanel {
    private static final Color[] ROW_COLORS = {
        new Color(0xE74C3C), new Color(0xE67E22), new Color(0xF1C40F),
        new Color(0x2ECC71), new Color(0x3498DB), new Color(0x9B59B6),
    };
    private static final Color BACKGROUND_COLOR = new Color(0x14161F);
    private static final Color PADDLE_FILL = new Color(0xECF0F1);
    private static final Color PADDLE_STROKE = new Color(0x95A5A6);
    private static final Color PADDLE_CENTER_MARK = new Color(0x3498DB);
    private static final Font HUD_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 16);
    private static final Font MESSAGE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 22);
    private static final Font POPUP_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 13);
    private static final BasicStroke PADDLE_BORDER_STROKE = new BasicStroke(1.5f);
    private static final int MAX_TRAIL_LENGTH = 8;

    private final BrickBreakerEngine engine;
    private final SoundEffects sound = new SoundEffects();
    private final Random random = new Random();
    private final Deque<Point2D.Double> ballTrail = new ArrayDeque<>();
    private final List<Particle> particles = new ArrayList<>();
    private final List<ScorePopup> popups = new ArrayList<>();
    private boolean[] previousBrickAlive;

    private boolean leftHeld;
    private boolean rightHeld;
    private boolean launchRequested;
    private boolean paused;
    private double shakeMagnitude;

    public GamePanel(BrickBreakerEngine engine) {
        this.engine = engine;
        syncBrickSnapshot();
        setPreferredSize(new Dimension((int) engine.config().width, (int) engine.config().height));
        setBackground(BACKGROUND_COLOR);
        setFocusable(true);
        addKeyListener(new Keys());
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                leftHeld = false;
                rightHeld = false;
                launchRequested = false;
            }
        });
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                if (!paused) {
                    engine.movePaddleTo(e.getX());
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (!paused) {
                    engine.movePaddleTo(e.getX());
                }
            }
        });
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                if (!paused && engine.status() == GameStatus.SERVING) {
                    launchRequested = true;
                }
            }
        });

        int frameMillis = (int) Math.round(engine.config().dt * 1000);
        new Timer(frameMillis, e -> tick()).start();
    }

    private void syncBrickSnapshot() {
        List<Brick> bricks = engine.bricks();
        previousBrickAlive = new boolean[bricks.size()];
        for (int i = 0; i < bricks.size(); i++) {
            previousBrickAlive[i] = bricks.get(i).alive;
        }
    }

    private void resetGame() {
        engine.reset();
        paused = false;
        launchRequested = false;
        shakeMagnitude = 0;
        ballTrail.clear();
        particles.clear();
        popups.clear();
        syncBrickSnapshot();
    }

    private void tick() {
        if (paused) {
            repaint();
            return;
        }

        Action action = Action.NONE;
        if (launchRequested && engine.status() == GameStatus.SERVING) {
            action = Action.LAUNCH;
            launchRequested = false;
        } else if (leftHeld && !rightHeld) {
            action = Action.LEFT;
        } else if (rightHeld && !leftHeld) {
            action = Action.RIGHT;
        }

        StepResult result = engine.step(action);
        handleFeedback(result);
        updateEffects(engine.config().dt);
        repaint();
    }

    private void handleFeedback(StepResult result) {
        if (result.bricksBroken() > 0) {
            spawnBrickBreakEffects(result.pointsGained());
            shakeMagnitude = Math.min(5.0, shakeMagnitude + 2.5);
            sound.playBrickBreak(engine.combo());
        }
        if (result.paddleHit()) {
            sound.playPaddleHit();
        }
        if (result.lifeLost()) {
            ballTrail.clear();
            shakeMagnitude = 5.0;
            sound.playLifeLost();
        }
        if (result.done() && result.status() == GameStatus.WON) {
            sound.playWin();
        }

        if (engine.status() == GameStatus.PLAYING) {
            Ball ball = engine.ball();
            ballTrail.addFirst(new Point2D.Double(ball.x, ball.y));
            while (ballTrail.size() > MAX_TRAIL_LENGTH) {
                ballTrail.removeLast();
            }
        } else {
            ballTrail.clear();
        }
    }

    private void spawnBrickBreakEffects(int pointsGained) {
        List<Brick> bricks = engine.bricks();
        if (previousBrickAlive.length != bricks.size()) {
            syncBrickSnapshot();
            return;
        }
        boolean popupSpawned = false;
        for (int i = 0; i < bricks.size(); i++) {
            Brick b = bricks.get(i);
            if (previousBrickAlive[i] && !b.alive) {
                previousBrickAlive[i] = false;
                Color color = ROW_COLORS[b.row % ROW_COLORS.length];
                double cx = b.x + b.width / 2;
                double cy = b.y + b.height / 2;
                for (int p = 0; p < 8; p++) {
                    double angle = random.nextDouble() * Math.PI * 2;
                    double speed = 60 + random.nextDouble() * 160;
                    particles.add(new Particle(cx, cy, Math.cos(angle) * speed,
                            Math.sin(angle) * speed - 40, color, 0.35 + random.nextDouble() * 0.2));
                }
                if (!popupSpawned) {
                    String text = engine.combo() > 1
                            ? "+" + pointsGained + " (" + engine.combo() + "x)"
                            : "+" + pointsGained;
                    popups.add(new ScorePopup(cx, cy, text, color));
                    popupSpawned = true;
                }
            }
        }
    }

    private void updateEffects(double dt) {
        shakeMagnitude = Math.max(0, shakeMagnitude - dt * 28.0);

        Iterator<Particle> particleIt = particles.iterator();
        while (particleIt.hasNext()) {
            Particle p = particleIt.next();
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.vy += 320 * dt;
            p.life -= dt;
            if (p.life <= 0) {
                particleIt.remove();
            }
        }

        Iterator<ScorePopup> popupIt = popups.iterator();
        while (popupIt.hasNext()) {
            ScorePopup popup = popupIt.next();
            popup.y -= 45 * dt;
            popup.life -= dt;
            if (popup.life <= 0) {
                popupIt.remove();
            }
        }
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        double shakeX = shakeMagnitude > 0 ? (random.nextDouble() * 2 - 1) * shakeMagnitude : 0;
        double shakeY = shakeMagnitude > 0 ? (random.nextDouble() * 2 - 1) * shakeMagnitude : 0;
        g2.translate(shakeX, shakeY);

        for (Brick b : engine.bricks()) {
            if (!b.alive) {
                continue;
            }
            g2.setColor(ROW_COLORS[b.row % ROW_COLORS.length]);
            g2.fill(new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 6, 6));
        }

        drawParticles(g2);
        drawPaddle(g2, engine.paddle());
        drawBallTrail(g2, engine.ball().radius);

        Ball ball = engine.ball();
        g2.setColor(Color.WHITE);
        g2.fill(new Ellipse2D.Double(ball.x - ball.radius, ball.y - ball.radius, ball.radius * 2, ball.radius * 2));

        drawPopups(g2);

        g2.translate(-shakeX, -shakeY);
        drawHud(g2);
        Toolkit.getDefaultToolkit().sync();
    }

    private void drawBallTrail(Graphics2D g2, double radius) {
        int index = 0;
        for (Point2D.Double pt : ballTrail) {
            index++;
            float fraction = 1.0f - (float) index / (MAX_TRAIL_LENGTH + 1);
            int alpha = Math.max(10, (int) (fraction * 90));
            double trailRadius = radius * (0.4 + 0.55 * fraction);
            g2.setColor(new Color(255, 255, 255, alpha));
            g2.fill(new Ellipse2D.Double(pt.x - trailRadius, pt.y - trailRadius,
                    trailRadius * 2, trailRadius * 2));
        }
    }

    private void drawParticles(Graphics2D g2) {
        for (Particle p : particles) {
            int alpha = Math.max(0, Math.min(255, (int) (255 * (p.life / p.maxLife))));
            g2.setColor(new Color(p.color.getRed(), p.color.getGreen(), p.color.getBlue(), alpha));
            g2.fill(new RoundRectangle2D.Double(p.x - 3, p.y - 3, 6, 6, 2, 2));
        }
    }

    private void drawPopups(Graphics2D g2) {
        g2.setFont(POPUP_FONT);
        FontMetrics fm = g2.getFontMetrics();
        for (ScorePopup popup : popups) {
            int alpha = Math.max(0, Math.min(255, (int) (255 * (popup.life / popup.maxLife))));
            g2.setColor(new Color(popup.color.getRed(), popup.color.getGreen(), popup.color.getBlue(), alpha));
            int textWidth = fm.stringWidth(popup.text);
            g2.drawString(popup.text, (int) (popup.x - textWidth / 2.0), (int) popup.y);
        }
    }

    /** Draw the paddle with a gently convex (arched) top matching the physics bounce. */
    private void drawPaddle(Graphics2D g2, Paddle p) {
        double edgeTop = p.y + 4;
        double middleTop = p.y;
        // A quadratic curve's midpoint is (start + 2 * control + end) / 4; solve for control.
        double control = 2 * middleTop - edgeTop;
        Path2D.Double shape = new Path2D.Double();
        shape.moveTo(p.left(), p.y + p.height);
        shape.lineTo(p.left(), edgeTop);
        shape.quadTo(p.x, control, p.right(), edgeTop);
        shape.lineTo(p.right(), p.y + p.height);
        shape.closePath();
        g2.setColor(PADDLE_FILL);
        g2.fill(shape);
        g2.setColor(PADDLE_STROKE);
        g2.setStroke(PADDLE_BORDER_STROKE);
        g2.draw(shape);
        // Subtle center aiming notch.
        g2.setColor(PADDLE_CENTER_MARK);
        g2.fill(new RoundRectangle2D.Double(p.x - 6, p.y + 4, 12, 4, 3, 3));
    }

    private void drawHud(Graphics2D g2) {
        g2.setColor(Color.LIGHT_GRAY);
        g2.setFont(HUD_FONT);
        g2.drawString("Score: " + engine.score(), 20, 30);

        if (engine.combo() > 1) {
            String comboText = "Combo: " + engine.combo() + "x";
            int comboWidth = g2.getFontMetrics().stringWidth(comboText);
            g2.setColor(new Color(0xF1C40F));
            g2.drawString(comboText, (getWidth() - comboWidth) / 2, 30);
            g2.setColor(Color.LIGHT_GRAY);
        }

        String lives = "Lives: " + engine.lives() + (sound.isMuted() ? "  [Muted]" : "");
        g2.drawString(lives, getWidth() - 20 - g2.getFontMetrics().stringWidth(lives), 30);

        String message = null;
        if (paused) {
            message = "Paused  —  Press P to resume";
        } else {
            message = switch (engine.status()) {
                case SERVING -> "Press SPACE or click to launch";
                case WON -> "You win!  Press R to play again";
                case GAME_OVER -> "Game over  —  Press R to play again";
                default -> null;
            };
        }
        if (message != null) {
            g2.setFont(MESSAGE_FONT);
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(Color.WHITE);
            g2.drawString(message, (getWidth() - fm.stringWidth(message)) / 2, getHeight() / 2 + 60);
        }
    }

    private static final class Particle {
        double x;
        double y;
        double vx;
        double vy;
        final Color color;
        double life;
        final double maxLife;

        Particle(double x, double y, double vx, double vy, Color color, double maxLife) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.color = color;
            this.life = maxLife;
            this.maxLife = maxLife;
        }
    }

    private static final class ScorePopup {
        final double x;
        double y;
        final String text;
        final Color color;
        double life;
        final double maxLife;

        ScorePopup(double x, double y, String text, Color color) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.color = color;
            this.maxLife = 0.65;
            this.life = maxLife;
        }
    }

    private final class Keys extends KeyAdapter {
        @Override
        public void keyPressed(KeyEvent e) {
            switch (e.getKeyCode()) {
                case KeyEvent.VK_LEFT, KeyEvent.VK_A -> leftHeld = true;
                case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> rightHeld = true;
                case KeyEvent.VK_SPACE, KeyEvent.VK_UP, KeyEvent.VK_W -> {
                    if (!paused && engine.status() == GameStatus.SERVING) {
                        launchRequested = true;
                    }
                }
                case KeyEvent.VK_P, KeyEvent.VK_ESCAPE -> {
                    if (engine.status() == GameStatus.PLAYING || engine.status() == GameStatus.SERVING) {
                        paused = !paused;
                    }
                }
                case KeyEvent.VK_M -> sound.setMuted(!sound.isMuted());
                case KeyEvent.VK_R -> resetGame();
                default -> {
                }
            }
        }

        @Override
        public void keyReleased(KeyEvent e) {
            switch (e.getKeyCode()) {
                case KeyEvent.VK_LEFT, KeyEvent.VK_A -> leftHeld = false;
                case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> rightHeld = false;
                default -> {
                }
            }
        }
    }
}
