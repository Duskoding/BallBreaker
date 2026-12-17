package duskis.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import org.junit.jupiter.api.Test;

/** Brick corners, the paddle's sweep and the minimum bounce angle. */
class BouncePhysicsTest {

    private static BrickBreakerEngine plainGame() {
        GameConfig config = new GameConfig();
        config.randomPaddleStart = false;
        config.randomServeAngle = false;
        config.brickChance = 1;
        config.targetBrick = false;
        BrickBreakerEngine game = new BrickBreakerEngine(config);
        game.reset(1);
        return game;
    }

    @Test
    void ballGrazingBrickCornerBouncesOff() {
        BrickBreakerEngine game = plainGame();
        Brick only = game.bricks().get(game.bricks().size() / 2);
        for (Brick b : new ArrayList<>(game.bricks())) {
            if (b != only) {
                game.removeBrick(b);
            }
        }
        Ball ball = game.ball();
        // Straight up, just left of the brick: only the edge of the ball catches its corner.
        ball.x = only.x - ball.radius / 2;
        ball.y = only.y + only.height + ball.radius + 2;
        ball.vx = 0;
        ball.vy = -game.config().ballSpeed;
        for (int i = 0; i < 10 && only.alive; i++) {
            game.step(Action.NONE);
        }
        assertFalse(only.alive, "the corner was hit");
        assertTrue(ball.vx < 0, "glanced off to the left");
        assertTrue(ball.vy > 0, "and back down");
        assertEquals(game.config().ballSpeed, ball.speed(), 1e-6);
    }

    @Test
    void paddleCannotJumpSidewaysOntoTheBall() {
        BrickBreakerEngine game = plainGame();
        Paddle paddle = game.paddle();
        Ball ball = game.ball();
        // Just right of the paddle, already level with its top face and falling.
        ball.x = paddle.right() + ball.radius + 6;
        ball.y = paddle.y + 1;
        ball.vx = 0;
        ball.vy = game.config().ballSpeed;
        game.step(Action.RIGHT);
        assertTrue(ball.vy > 0, "the side of the paddle doesn't catch a ball that's already level with it");
    }

    @Test
    void ballNeverBouncesAlmostSideways() {
        BrickBreakerEngine game = plainGame();
        Ball ball = game.ball();
        double speed = game.config().ballSpeed;
        double shallow = Math.toRadians(3);
        ball.x = ball.radius + 1;
        ball.y = game.config().height / 2;
        ball.vx = -speed * Math.cos(shallow);
        ball.vy = -speed * Math.sin(shallow);
        game.step(Action.NONE);
        assertTrue(ball.vx > 0, "bounced off the left wall");
        double angle = Math.toDegrees(Math.asin(Math.abs(ball.vy) / ball.speed()));
        assertEquals(game.config().minVerticalAngleDegrees, angle, 1e-6);
        assertEquals(speed, ball.speed(), 1e-6);
    }

    @Test
    void paddleSpeedsUpAndStopsDead() {
        BrickBreakerEngine game = plainGame();
        GameConfig c = game.config();
        Paddle paddle = game.paddle();
        double start = paddle.x;
        game.step(Action.RIGHT);
        double tap = paddle.x - start;
        assertEquals(c.paddleAcceleration * c.dt * c.dt, tap, 1e-9, "one tap moves a little");
        for (int i = 0; i < 20; i++) {
            game.step(Action.RIGHT);
        }
        assertEquals(c.paddleSpeed, game.paddleVelocity(), 1e-9, "full speed after holding");
        game.step(Action.NONE);
        assertEquals(0, game.paddleVelocity(), 0, "stops dead");
        double before = paddle.x;
        game.step(Action.LEFT);
        assertEquals(-tap, paddle.x - before, 1e-9, "turning round starts slow again");
    }

    @Test
    void noAccelerationMeansFullSpeedAtOnce() {
        GameConfig c = new GameConfig();
        c.randomPaddleStart = false;
        c.paddleAcceleration = 0;
        BrickBreakerEngine game = new BrickBreakerEngine(c);
        double start = game.paddle().x;
        game.step(Action.RIGHT);
        assertEquals(c.paddleSpeed * c.dt, game.paddle().x - start, 1e-9);
    }

    @Test
    void ballHittingTheSeamBetweenTwoBricksBouncesStraightBack() {
        BrickBreakerEngine game = plainGame();
        // Two neighbours in the bottom row; the ball goes straight up the gap between them.
        Brick left = null;
        Brick right = null;
        for (Brick b : game.bricks()) {
            if (b.row == game.config().brickRows - 1 && b.column == 4) {
                left = b;
            }
            if (b.row == game.config().brickRows - 1 && b.column == 5) {
                right = b;
            }
        }
        Ball ball = game.ball();
        ball.x = (left.x + left.width + right.x) / 2;
        ball.y = left.y + left.height + ball.radius + 2;
        ball.vx = 0;
        ball.vy = -game.config().ballSpeed;
        for (int i = 0; i < 10 && left.alive && right.alive; i++) {
            game.step(Action.NONE);
        }
        assertTrue(!left.alive || !right.alive, "one of them broke");
        assertEquals(0, ball.vx, 1e-9, "no sideways kick from one brick's corner");
        assertTrue(ball.vy > 0);
    }
}
