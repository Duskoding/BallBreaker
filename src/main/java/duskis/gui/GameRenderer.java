package duskis.gui;

import duskis.engine.Ball;
import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Paddle;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** Draws the bricks, paddle and ball. Shared by the game window and the AI viewer. */
final class GameRenderer {
    static final Color BACKGROUND = new Color(0x14161F);
    private static final Color[] ROW_COLORS = {
        new Color(0xE74C3C), new Color(0xE67E22), new Color(0xF1C40F),
        new Color(0x2ECC71), new Color(0x3498DB), new Color(0x9B59B6),
    };

    private GameRenderer() {
    }

    static void drawWorld(Graphics2D g2, BrickBreakerEngine engine) {
        drawWorld(g2, engine, engine.paddle().x);
    }

    /** Draw the world with the paddle drawn at {@code paddleX} instead of its real position. */
    static void drawWorld(Graphics2D g2, BrickBreakerEngine engine, double paddleX) {
        for (Brick b : engine.bricks()) {
            if (!b.alive) {
                continue;
            }
            g2.setColor(ROW_COLORS[b.row % ROW_COLORS.length]);
            g2.fill(new RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 6, 6));
        }

        drawTarget(g2, engine);

        Paddle real = engine.paddle();
        drawPaddle(g2, paddleX == real.x ? real : new Paddle(paddleX, real.y, real.width, real.height));

        Ball ball = engine.ball();
        g2.setColor(Color.WHITE);
        g2.fill(new Ellipse2D.Double(ball.x - ball.radius, ball.y - ball.radius, ball.radius * 2, ball.radius * 2));
    }

    /**
     * Mark the target brick: a pulsing white outline, a crosshair, and how many times its normal
     * points it is worth.
     */
    /**
     * Draw the target streak (e.g. "Streak x3  +100 next") just right of the score, while two or
     * more targets have been hit in a row. The caller has already drawn the score at (20, 30).
     */
    static void drawStreak(Graphics2D g2, BrickBreakerEngine engine, int scoreRight) {
        int streak = engine.targetStreak();
        if (streak < 2) {
            return;
        }
        int nextBonus = engine.config().targetStreakBonus * streak;
        String text = "Streak x" + streak + "  +" + nextBonus + " next";
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
        g2.setColor(new Color(0xF1C40F));
        g2.drawString(text, scoreRight + 16, 30);
    }

    private static void drawTarget(Graphics2D g2, BrickBreakerEngine engine) {
        Brick t = engine.target();
        if (t == null) {
            return;
        }
        // One pulse a second (60 steps), going from faint to full.
        double pulse = 0.5 + 0.5 * Math.sin(engine.stepCount() * 2 * Math.PI / 60.0);
        float grow = (float) (2 + 3 * pulse);
        g2.setColor(new Color(255, 255, 255, (int) (90 + 165 * pulse)));
        g2.setStroke(new BasicStroke(3f));
        g2.draw(new RoundRectangle2D.Double(t.x - grow, t.y - grow, t.width + 2 * grow, t.height + 2 * grow, 10, 10));

        double cx = t.x + t.width / 2;
        double cy = t.y + t.height / 2;
        double r = t.height / 2 - 3;
        g2.setColor(Color.WHITE);
        g2.setStroke(new BasicStroke(2f));
        g2.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g2.draw(new Line2D.Double(cx - r - 5, cy, cx - r + 3, cy));
        g2.draw(new Line2D.Double(cx + r - 3, cy, cx + r + 5, cy));

        String label = "x" + engine.config().targetPointsMultiplier;
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        g2.drawString(label, (float) (t.x + t.width - g2.getFontMetrics().stringWidth(label) - 4),
                (float) (cy + 4));
    }

    /** Draw the paddle with a gently concave (dipped) top so the bounce behaviour is visible. */
    private static void drawPaddle(Graphics2D g2, Paddle p) {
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
}
