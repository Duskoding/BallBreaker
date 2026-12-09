package duskis.gui;

import duskis.engine.Ball;
import duskis.engine.Brick;
import duskis.engine.BrickBreakerEngine;
import duskis.engine.Paddle;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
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

        Paddle real = engine.paddle();
        drawPaddle(g2, paddleX == real.x ? real : new Paddle(paddleX, real.y, real.width, real.height));

        Ball ball = engine.ball();
        g2.setColor(Color.WHITE);
        g2.fill(new Ellipse2D.Double(ball.x - ball.radius, ball.y - ball.radius, ball.radius * 2, ball.radius * 2));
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
